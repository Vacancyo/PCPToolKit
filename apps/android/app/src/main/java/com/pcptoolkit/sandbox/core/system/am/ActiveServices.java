package com.pcptoolkit.sandbox.core.system.am;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.IEmpty;
import com.pcptoolkit.sandbox.core.system.SandboxProcessManagerService;
import com.pcptoolkit.sandbox.core.system.ProcessRecord;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.entity.UnbindRecord;
import com.pcptoolkit.sandbox.entity.am.RunningServiceInfo;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.proxy.record.ProxyServiceRecord;
import com.pcptoolkit.sandbox.utils.Slog;

public class ActiveServices {
    public static final String TAG = "ActiveServices";
    private static final ThreadPoolExecutor DISPATCH = new ThreadPoolExecutor(1, 1, 30,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(128), r -> new Thread(r, "SandboxServiceDispatch"));

    // All registry mutations use this monitor. Do not perform guest IPC or
    // initialize a process under it: a guest can synchronously call back.
    private final Map<Intent.FilterComparison, RunningServiceRecord> records = new HashMap<>();
    private final Map<IBinder, RunningServiceRecord> tokens = new HashMap<>();
    private final Map<IBinder, Connection> connections = new HashMap<>();

    public ComponentName startService(Intent intent, String resolvedType, boolean requireForeground, int userId) {
        ServiceInfo info = resolveService(intent, resolvedType, userId);
        if (info == null) return null;
        ProcessRecord process = startProcess(info, userId);
        synchronized (this) {
            if (!live(process)) return null;
            RunningServiceRecord record = getOrCreate(intent, info, process);
            int previous = record.startId;
            boolean wasStarted = record.started;
            int epoch = record.stopEpoch;
            int id = ++record.startId;
            record.started = true;
            Intent stub = stub(intent, record, id);
            try {
                DISPATCH.execute(() -> {
                    synchronized (ActiveServices.this) {
                        if (!current(record) || !record.started || record.stopEpoch != epoch || !live(process)) return;
                    }
                    try {
                        SandboxEngine.getContext().startService(stub);
                    } catch (RuntimeException e) {
                        Slog.w(TAG, "Service start failed", e);
                        synchronized (ActiveServices.this) {
                            if (current(record) && record.startId == id) {
                                record.started = wasStarted;
                                if (!record.started && record.connections.isEmpty()) remove(record);
                            }
                        }
                    }
                });
            } catch (RuntimeException e) {
                record.startId = previous;
                record.started = wasStarted;
                if (!record.started && record.connections.isEmpty()) remove(record);
                return null;
            }
        }
        return new ComponentName(info.packageName, info.name);
    }

    public int stopService(Intent intent, String resolvedType, int userId) {
        RunningServiceRecord record;
        synchronized (this) {
            record = find(intent);
            if (record == null || !record.started) return 0;
            record.started = false;
            record.stopEpoch++;
            if (!record.connections.isEmpty()) return 1;
            remove(record);
        }
        stopClient(record);
        return 1;
    }

    private void stopClient(RunningServiceRecord record) {
        // The token travels with the stop request, so a late callback cannot
        // destroy a replacement service having the same Intent.
        try {
            if (live(record.process)) {
                var thread = record.process.bActivityThread;
                if (thread != null) thread.stopService(stub(record.intent, record, record.startId));
            }
        } catch (RemoteException | RuntimeException e) {
            synchronized (this) {
                if (current(record) && !record.started && record.connections.isEmpty()) remove(record);
            }
        }
    }

    public Intent bindService(Intent intent, IBinder binder, String resolvedType, int userId) {
        ServiceInfo info = resolveService(intent, resolvedType, userId);
        if (info == null) return intent;
        ProcessRecord process = startProcess(info, userId);
        synchronized (this) {
            if (!live(process)) return null;
            RunningServiceRecord record = getOrCreate(intent, info, process);
            if (binder != null) {
                Connection connection = connections.get(binder);
                if (connection == null) {
                    connection = new Connection(binder);
                    final Connection expected = connection;
                    connection.death = () -> {
                        synchronized (ActiveServices.this) {
                            if (connections.get(binder) == expected) disconnect(expected);
                        }
                    };
                    try {
                        binder.linkToDeath(connection.death, 0);
                    } catch (RemoteException e) {
                        if (!record.started && record.connections.isEmpty()) remove(record);
                        return null;
                    }
                    connections.put(binder, connection);
                }
                connection.services.add(record);
                record.connections.add(connection);
            }
            return stub(intent, record, record.startId);
        }
    }

    public synchronized void unbindService(IBinder binder, int userId) {
        Connection connection = connections.get(binder);
        if (connection != null) disconnect(connection);
    }

    private void disconnect(Connection connection) {
        connections.remove(connection.binder, connection);
        try { connection.binder.unlinkToDeath(connection.death, 0); } catch (RuntimeException ignored) {}
        for (RunningServiceRecord record : connection.services) record.connections.remove(connection);
        connection.services.clear();
    }

    public void stopServiceToken(ComponentName className, IBinder token, int userId) {
        RunningServiceRecord record;
        synchronized (this) {
            record = tokens.get(token);
            if (record == null || !record.started) return;
            record.started = false;
            record.stopEpoch++;
            if (!record.connections.isEmpty()) return;
            remove(record);
        }
        stopClient(record);
    }

    public void onStartCommand(Intent proxyIntent, int userId) {
        // start already registered before system dispatch.
    }

    public synchronized void onServiceDestroy(Intent proxyIntent, int userId) {
        RunningServiceRecord record = fromCallback(proxyIntent);
        if (record != null && ServiceLifecyclePolicy.canRemoveAfterDestroy(current(record), record.started,
                record.startId, ProxyServiceRecord.create(proxyIntent).startId, record.connections.size())) remove(record);
    }

    public synchronized UnbindRecord onServiceUnbind(Intent proxyIntent, int userId) {
        RunningServiceRecord record = fromCallback(proxyIntent);
        if (record == null) return null;
        UnbindRecord result = new UnbindRecord();
        result.setComponentName(new ComponentName(record.info.packageName, record.info.name));
        result.setBindCount(record.connections.size());
        result.setStartId(record.started ? record.startId : 0);
        return result;
    }

    // Identity, not package/process name, protects a new instance from a late death.
    public synchronized void onProcessDied(ProcessRecord dead) {
        for (RunningServiceRecord record : new ArrayList<>(records.values())) {
            if (record.process == dead) remove(record);
        }
    }

    private RunningServiceRecord fromCallback(Intent intent) {
        if (intent == null) return null;
        ProxyServiceRecord proxy = ProxyServiceRecord.create(intent);
        RunningServiceRecord record = tokens.get(proxy.token);
        if (record == null || record.process != SandboxProcessManagerService.get()
                .findProcessByPid(Binder.getCallingPid())) return null;
        return record;
    }

    private RunningServiceRecord getOrCreate(Intent intent, ServiceInfo info, ProcessRecord process) {
        RunningServiceRecord old = find(intent);
        if (old != null && old.process == process) return old;
        if (old != null) remove(old);
        RunningServiceRecord record = new RunningServiceRecord(new Intent(intent), info, process);
        records.put(record.key, record);
        tokens.put(record, record);
        return record;
    }

    private RunningServiceRecord find(Intent intent) {
        return intent == null ? null : records.get(new Intent.FilterComparison(intent));
    }

    private boolean current(RunningServiceRecord record) {
        return records.get(record.key) == record;
    }

    private void remove(RunningServiceRecord record) {
        records.remove(record.key, record);
        tokens.remove(record, record);
        for (Connection connection : new ArrayList<>(record.connections)) {
            connection.services.remove(record);
            if (connection.services.isEmpty()) disconnect(connection);
        }
        record.connections.clear();
    }

    private Intent stub(Intent target, RunningServiceRecord record, int startId) {
        Intent intent = new Intent();
        intent.setComponent(new ComponentName(SandboxEngine.getHostPkg(),
                ProxyManifest.getProxyService(record.process.bpid)));
        intent.setAction(UUID.randomUUID().toString());
        ProxyServiceRecord.saveStub(intent, target, record.info, record, record.process.userId, startId);
        return intent;
    }

    private static boolean live(ProcessRecord process) {
        return SandboxProcessManagerService.get().isCurrentLiveProcess(process);
    }

    private static ProcessRecord startProcess(ServiceInfo info, int userId) {
        ProcessRecord process = SandboxProcessManagerService.get().startProcessLocked(
                info.packageName, info.processName, userId, -1, Binder.getCallingPid());
        if (process == null) throw new IllegalStateException("Unable to create " + info.name);
        return process;
    }

    private ServiceInfo resolveService(Intent intent, String resolvedType, int userId) {
        ResolveInfo resolve = SandboxPackageManagerService.get().resolveService(intent, 0, resolvedType, userId);
        return resolve == null ? null : resolve.serviceInfo;
    }

    public RunningServiceInfo getRunningServiceInfo(String callerPackage, int userId) {
        ActivityManager manager = (ActivityManager) SandboxEngine.getContext().getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningServiceInfo> running = manager.getRunningServices(Integer.MAX_VALUE);
        RunningServiceInfo result = new RunningServiceInfo();
        if (running == null) return result;
        List<RunningServiceRecord> snapshot;
        synchronized (this) { snapshot = new ArrayList<>(records.values()); }
        for (RunningServiceRecord record : snapshot) {
            if (record.process.userId != userId || !callerPackage.equals(record.info.packageName)
                    || !live(record.process)) continue;
            for (ActivityManager.RunningServiceInfo real : running) {
                if (real.pid != record.process.pid) continue;
                ActivityManager.RunningServiceInfo copy = new ActivityManager.RunningServiceInfo();
                copy.pid = real.pid;
                copy.uid = real.uid;
                copy.process = record.process.processName;
                copy.service = new ComponentName(record.info.packageName, record.info.name);
                copy.foreground = real.foreground;
                copy.activeSince = real.activeSince;
                copy.started = record.started;
                result.runningServiceInfoList.add(copy);
                break;
            }
        }
        return result;
    }

    public IBinder peekService(Intent intent, String resolvedType, int userId) {
        ServiceInfo info = resolveService(intent, resolvedType, userId);
        if (info == null) return null;
        ProcessRecord process = SandboxProcessManagerService.get().findProcessRecord(info.packageName, info.processName, userId);
        if (process == null) return null;
        try {
            var thread = process.bActivityThread;
            return thread == null ? null : thread.peekService(intent);
        } catch (RemoteException e) { return null; }
    }

    private static final class RunningServiceRecord extends IEmpty.Stub {
        final Intent intent;
        final Intent.FilterComparison key;
        final ServiceInfo info;
        final ProcessRecord process;
        final Set<Connection> connections = new HashSet<>();
        int stopEpoch;
        volatile int startId;
        volatile boolean started;
        RunningServiceRecord(Intent intent, ServiceInfo info, ProcessRecord process) {
            this.intent = intent;
            this.key = new Intent.FilterComparison(intent);
            this.info = info;
            this.process = process;
        }
    }

    private static final class Connection {
        final IBinder binder;
        IBinder.DeathRecipient death;
        final Set<RunningServiceRecord> services = new HashSet<>();
        Connection(IBinder binder) { this.binder = binder; }
    }
}
