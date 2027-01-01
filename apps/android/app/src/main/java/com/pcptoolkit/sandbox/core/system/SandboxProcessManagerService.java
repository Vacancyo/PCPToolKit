package com.pcptoolkit.sandbox.core.system;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import android.os.RemoteException;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.AbstractMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.ISandboxActivityThread;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.notification.SandboxNotificationManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.core.system.am.SandboxActivityManagerService;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.entity.AppConfig;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.ApplicationThreadCompat;
import com.pcptoolkit.sandbox.compat.android.BundleCompat;
import com.pcptoolkit.sandbox.utils.provider.ProviderCall;


public class SandboxProcessManagerService implements ISystemService {
    public static final String TAG = "BProcessManager";

    public static SandboxProcessManagerService instance = new SandboxProcessManagerService();
    private final Map<Integer, Map<String, ProcessRecord>> processMap = new HashMap<>();
    private final List<ProcessRecord> pidsSelfLocked = new ArrayList<>();
    // Slot reservations survive cancellation until the initializer/kill has finished.
    private final Map<Integer, ProcessRecord> initializingSlots = new HashMap<>();
    private final Set<Integer> retiringSlots = new HashSet<>();
    private final Object processLock = new Object();
    private final Object speedDispatchLock = new Object();

    public static SandboxProcessManagerService get() {
        return instance;
    }

    public void setGameSpeed(float speed) {
        // Serialize speed updates without holding the process registry lock over IPC.
        synchronized (speedDispatchLock) {
            List<Map.Entry<ProcessRecord, ISandboxActivityThread>> targets = new ArrayList<>();
            synchronized (processLock) {
                for (ProcessRecord record : pidsSelfLocked) {
                    if (record.bActivityThread != null) {
                        targets.add(new AbstractMap.SimpleImmutableEntry<>(record, record.bActivityThread));
                    }
                }
            }
            for (Map.Entry<ProcessRecord, ISandboxActivityThread> target : targets) {
                ProcessRecord record = target.getKey();
                ISandboxActivityThread thread = target.getValue();
                synchronized (processLock) {
                    if (!isCurrentLiveProcessLocked(record) || record.bActivityThread != thread) {
                        continue;
                    }
                }
                try {
                    thread.setGameSpeed(speed);
                } catch (RemoteException e) {
                    Slog.w(TAG, "Unable to set speed for " + record.processName, e);
                }
            }
        }
    }

    public ProcessRecord startProcessLocked(String packageName, String processName, int userId, int bpid, int callingPid) {
        if (bpid < -1 || bpid >= ProxyManifest.FREE_COUNT) {
            Slog.w(TAG, "Ignoring invalid proxy process slot: " + bpid);
            return null;
        }
        SandboxPackageManagerService pm = SandboxPackageManagerService.get();
        if (pm.isPackageMutating(packageName)) return null;
        SandboxPackageSettings packageVersion = pm.getSandboxPackageSetting(packageName);
        ApplicationInfo info = pm.getApplicationInfo(packageName, 0, userId);
        if (info == null)
            return null;
        final int appId = pm.getAppId(packageName);
        final int buid = SandboxUserHandle.getUid(userId, appId);
        final int callingBuid = getSandboxUidByPidOrPackageName(callingPid, packageName);
        final ProcessRecord app;
        final boolean joinPending;
        synchronized (processLock) {
            // A replacement may have completed between reading ApplicationInfo and reserving a slot.
            if (pm.isPackageMutating(packageName)
                    || pm.getSandboxPackageSetting(packageName) != packageVersion) return null;
            ProcessRecord pending = null;
            for (ProcessRecord candidate : initializingSlots.values()) {
                if (processKey(candidate) == buid && processName.equals(candidate.processName)) {
                    pending = candidate;
                    break;
                }
            }
            joinPending = pending != null;
            if (joinPending) {
                app = pending;
                if (isCurrentLiveProcessLocked(app)) return app;
                if (app.dead) return null;
            } else {
                Map<String, ProcessRecord> byName = processMap.get(buid);
                ProcessRecord previous = byName == null ? null : byName.get(processName);
                if (previous != null) {
                    if (isCurrentLiveProcessLocked(previous)) return previous;
                    detachProcessLocked(previous);
                }
                if (bpid == -1) {
                    Set<Integer> occupied = getOccupiedSlots();
                    for (int i = 0; i < ProxyManifest.FREE_COUNT; i++) {
                        if (!occupied.contains(i) && isSlotAvailableLocked(i)) {
                            bpid = i;
                            break;
                        }
                    }
                }
                if (bpid < 0 || !isSlotAvailableLocked(bpid)) {
                    Slog.w(TAG, "No available proxy process slot");
                    return null;
                }
                app = new ProcessRecord(info, processName);
                app.uid = Process.myUid();
                app.bpid = bpid;
                app.buid = appId;
                app.callingBUid = callingBuid;
                app.userId = userId;
                processMap.computeIfAbsent(buid, key -> new HashMap<>()).put(processName, app);
                pidsSelfLocked.add(app);
                initializingSlots.put(bpid, app);
            }
        }
        if (joinPending) {
            // An initializing process can synchronously call back into this service.
            // It must never block on the Provider call that launched itself.
            if (callingPid > 0 && callingPid == getPid(SandboxEngine.getContext(),
                    ProxyManifest.getProcessName(app.bpid))) return null;
            try {
                if (!app.initializationComplete.await(2, java.util.concurrent.TimeUnit.SECONDS)) return null;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return null;
            }
            return isCurrentLiveProcess(app) ? app : null;
        }

        boolean committed = false;
        IBinder client = null;
        int pid = -1;
        try {
            Bundle request = new Bundle();
            request.putParcelable(AppConfig.KEY, app.getClientConfig());
            Bundle reply = ProviderCall.callSafely(app.getProviderAuthority(), "_Black_|_init_process_", null, request);
            client = reply == null ? null : BundleCompat.getBinder(reply, "_Black_|_client_");
            if (client == null || !client.isBinderAlive()) return null;
            pid = getPid(SandboxEngine.getContext(), ProxyManifest.getProcessName(app.bpid));
            ISandboxActivityThread thread = ISandboxActivityThread.Stub.asInterface(client);
            if (thread == null) return null;
            android.os.IInterface applicationThread = ApplicationThreadCompat.asInterface(thread.getActivityThread());
            synchronized (processLock) {
                if (!isCurrentRegisteredLocked(app) || app.dead || !client.isBinderAlive()) return null;
                IBinder.DeathRecipient recipient = () -> onProcessDie(app);
                client.linkToDeath(recipient, 0);
                app.clientBinder = client;
                app.deathRecipient = recipient;
                app.bActivityThread = thread;
                app.appThread = applicationThread;
                app.pid = pid;
                if (!client.isBinderAlive()) return null;
                createProc(app);
                app.attached = true;
                committed = true;
                return app;
            }
        } catch (Exception e) {
            Slog.w(TAG, "Unable to initialize proxy process " + processName, e);
            return null;
        } finally {
            try {
                if (!committed) {
                    synchronized (processLock) {
                        detachProcessLocked(app);
                    }
                    // Only terminate a client that actually replied for this reserved slot.
                    if (client != null && client.isBinderAlive() && pid > 0
                            && pid == getPid(SandboxEngine.getContext(), ProxyManifest.getProcessName(app.bpid))) {
                        app.pid = pid;
                        app.kill();
                    }
                }
            } finally {
                synchronized (processLock) {
                    initializingSlots.remove(app.bpid);
                }
                app.initializationComplete.countDown();
            }
        }
    }

    private boolean isSlotAvailableLocked(int slot) {
        return !initializingSlots.containsKey(slot) && !retiringSlots.contains(slot)
                && findRecordByBpidLocked(slot) == null;
    }

    private int processKey(ProcessRecord record) {
        return SandboxUserHandle.getUid(record.userId, record.buid);
    }

    private boolean isCurrentRegisteredLocked(ProcessRecord record) {
        if (record == null) return false;
        Map<String, ProcessRecord> byName = processMap.get(processKey(record));
        return byName != null && byName.get(record.processName) == record;
    }

    private boolean isCurrentLiveProcessLocked(ProcessRecord record) {
        if (record == null || record.dead || !record.attached || !isCurrentRegisteredLocked(record)) {
            return false;
        }
        ISandboxActivityThread thread = record.bActivityThread;
        if (thread == null) return false;
        try {
            IBinder binder = thread.asBinder();
            return binder != null && binder.isBinderAlive();
        } catch (Throwable error) {
            return false;
        }
    }

    /** 当前注册实例、初始化完成且 client Binder 仍存活。 */
    public boolean isCurrentLiveProcess(ProcessRecord record) {
        synchronized (processLock) {
            return isCurrentLiveProcessLocked(record);
        }
    }

    /** 指定虚拟包/用户是否仍有当前有效的 app client。 */
    public boolean hasLivePackageProcess(String packageName, int userId) {
        synchronized (processLock) {
            int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> byName = processMap.get(buid);
            if (byName == null) return false;
            for (ProcessRecord record : byName.values()) {
                if (isCurrentLiveProcessLocked(record)) return true;
            }
            return false;
        }
    }

    private ProcessRecord findRecordByBpidLocked(int bpid) {
        for (ProcessRecord record : pidsSelfLocked) {
            if (record.bpid == bpid && !record.dead) return record;
        }
        return null;
    }

    private boolean hasLiveRecordUsingBpidLocked(int bpid) {
        for (ProcessRecord record : pidsSelfLocked) {
            if (record.bpid == bpid && isCurrentLiveProcessLocked(record)) return true;
        }
        return false;
    }

    private boolean hasLiveRecordForPackageLocked(String packageName, int userId) {
        for (ProcessRecord record : pidsSelfLocked) {
            if (record.userId == userId
                    && record.getPackageName().equals(packageName)
                    && isCurrentLiveProcessLocked(record)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 从注册表移除指定实例；只移除仍指向该实例的条目，迟到死亡回调不会影响同名新实例。
     * @return 该实例此前是否仍注册。
     */
    private boolean detachProcessLocked(ProcessRecord record) {
        if (record == null) return false;
        boolean wasCurrent = isCurrentRegisteredLocked(record);
        int key = processKey(record);
        Map<String, ProcessRecord> byName = processMap.get(key);
        if (byName != null && byName.get(record.processName) == record) {
            byName.remove(record.processName);
            if (byName.isEmpty()) processMap.remove(key);
        }
        pidsSelfLocked.remove(record);
        IBinder client = record.clientBinder;
        IBinder.DeathRecipient recipient = record.deathRecipient;
        record.clientBinder = null;
        record.deathRecipient = null;
        if (client != null && recipient != null) {
            try {
                client.unlinkToDeath(recipient, 0);
            } catch (Throwable ignored) {
            }
        }
        record.dead = true;
        record.attached = false;
        record.bActivityThread = null;
        record.appThread = null;
        return wasCurrent;
    }

    private Set<Integer> getOccupiedSlots() {
        ActivityManager manager = (ActivityManager) SandboxEngine.getContext().getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> running = manager.getRunningAppProcesses();
        if (running == null) throw new IllegalStateException("Cannot query proxy processes");
        Set<Integer> occupied = new HashSet<>();
        for (ActivityManager.RunningAppProcessInfo process : running) {
            int slot = parseBPid(process.processName);
            if (slot >= 0) occupied.add(slot);
        }
        return occupied;
    }

    public void restartAppProcess(String packageName, String processName, int userId) {
        int callingPid = Binder.getCallingPid();
        if (findProcessByPid(callingPid) == null) {
            int slot = parseBPid(getProcessName(SandboxEngine.getContext(), callingPid));
            if (slot >= 0) startProcessLocked(packageName, processName, userId, slot, callingPid);
        }
    }

    private int parseBPid(String stubProcessName) {
        String prefix;
        if (stubProcessName == null) {
            return -1;
        } else {
            prefix = SandboxEngine.getHostPkg() + ":p";
        }
        if (stubProcessName.startsWith(prefix)) {
            try {
                return Integer.parseInt(stubProcessName.substring(prefix.length()));
            } catch (NumberFormatException e) {
                
            }
        }
        return -1;
    }

    public void onProcessDie(ProcessRecord record) {
        if (record == null) return;
        boolean cleanupPackage;
        synchronized (processLock) {
            if (!detachProcessLocked(record)) return;
            cleanupPackage = !hasLiveRecordForPackageLocked(record.getPackageName(), record.userId);
            // Keep filesystem cleanup ordered with slot reservation and creation.
            if (!hasLiveRecordUsingBpidLocked(record.bpid)) removeProc(record);
        }
        finishProcessRemoval(record, cleanupPackage);
    }

    private void finishProcessRemoval(ProcessRecord record, boolean cleanupPackage) {
        try {
            if (cleanupPackage) {
                SandboxNotificationManagerService.get().deletePackageNotification(record.getPackageName(), record.userId);
            }
        } catch (RuntimeException error) {
            Slog.w(TAG, "Notification cleanup failed", error);
        } finally {
            // All lifecycle callbacks are invoked after releasing the registry lock.
            SandboxActivityManagerService.get().onVirtualProcessDied(record);
        }
    }

    public ProcessRecord findProcessRecord(String packageName, String processName, int userId) {
        synchronized (processLock) {
            int appId = SandboxPackageManagerService.get().getAppId(packageName);
            int buid = SandboxUserHandle.getUid(userId, appId);
            Map<String, ProcessRecord> processRecordMap = processMap.get(buid);
            if (processRecordMap == null)
                return null;
            ProcessRecord record = processRecordMap.get(processName);
            return isCurrentLiveProcessLocked(record) ? record : null;
        }
    }

    public void killAllByPackageName(String packageName) {
        List<ProcessRecord> dead = new ArrayList<>();
        synchronized (processLock) {
            int appId = SandboxPackageManagerService.get().getAppId(packageName);
            List<ProcessRecord> snapshot = new ArrayList<>(pidsSelfLocked);
            for (ProcessRecord processRecord : snapshot) {
                int appId1 = SandboxUserHandle.getAppId(processRecord.buid);
                if (appId == appId1) {
                    if (detachProcessLocked(processRecord)) {
                        retiringSlots.add(processRecord.bpid);
                        dead.add(processRecord);
                    }
                }
            }
        }
        notifyKilled(dead);
    }

    /**
     * Host cold-launch recovery: retire only the old, currently registered
     * client processes of this package/user. Never kill an unverified PID.
     * The activity stack lock is held by the caller, not the process lock.
     */
    public boolean retirePackageForColdLaunch(String packageName, int userId) {
        List<ProcessRecord> targets = new ArrayList<>();
        List<IBinder> clients = new ArrayList<>();
        synchronized (processLock) {
            for (ProcessRecord record : initializingSlots.values()) {
                if (record.userId == userId && packageName.equals(record.getPackageName())
                        && !record.attached && !record.dead) return false;
            }
            for (ProcessRecord record : pidsSelfLocked) {
                if (record.userId != userId || !packageName.equals(record.getPackageName())
                        || !isCurrentLiveProcessLocked(record)) continue;
                if (record.pid <= 0 || record.pid != getPid(SandboxEngine.getContext(),
                        ProxyManifest.getProcessName(record.bpid))) {
                    Slog.w(TAG, "Cannot verify previous process PID for " + packageName);
                    return false;
                }
                targets.add(record);
                clients.add(record.clientBinder);
            }
            for (ProcessRecord record : targets) {
                retiringSlots.add(record.bpid);
                Slog.d(TAG, "Retiring taskless process " + record.processName + " pid=" + record.pid);
                record.kill();
            }
        }
        try {
            // killProcess is asynchronous. Wait for Binder death, not for the
            // death callback (which also needs the caller's activity stack lock).
            long deadline = android.os.SystemClock.elapsedRealtime() + 1000L;
            for (int i = 0; i < targets.size(); i++) {
                IBinder client = clients.get(i);
                while (client != null && client.isBinderAlive()) {
                    if (android.os.SystemClock.elapsedRealtime() >= deadline) return false;
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
                onProcessDie(targets.get(i));
            }
            return !hasLivePackageProcess(packageName, userId);
        } finally {
            synchronized (processLock) {
                for (ProcessRecord record : targets) retiringSlots.remove(record.bpid);
            }
        }
    }

    public void killPackageAsUser(String packageName, int userId) {
        List<ProcessRecord> dead = new ArrayList<>();
        synchronized (processLock) {
            int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> process = processMap.get(buid);
            if (process == null)
                return;
            for (ProcessRecord value : new ArrayList<>(process.values())) {
                if (detachProcessLocked(value)) {
                    retiringSlots.add(value.bpid);
                    dead.add(value);
                }
            }
        }
        notifyKilled(dead);
    }

    private void notifyKilled(List<ProcessRecord> dead) {
        for (ProcessRecord record : dead) {
            try {
                record.kill();
                synchronized (processLock) {
                    removeProc(record);
                }
                boolean cleanupPackage;
                synchronized (processLock) {
                    cleanupPackage = !hasLiveRecordForPackageLocked(record.getPackageName(), record.userId);
                }
                finishProcessRemoval(record, cleanupPackage);
            } finally {
                synchronized (processLock) {
                    retiringSlots.remove(record.bpid);
                }
            }
        }
    }

    public List<ProcessRecord> getPackageProcessAsUser(String packageName, int userId) {
        synchronized (processLock) {
            int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> process = processMap.get(buid);
            if (process == null)
                return new ArrayList<>();
            List<ProcessRecord> live = new ArrayList<>();
            for (ProcessRecord record : process.values()) {
                if (isCurrentLiveProcessLocked(record)) live.add(record);
            }
            return live;
        }
    }

    public int getSandboxUidByPidOrPackageName(int pid, String packageName) {
        ProcessRecord callingProcess = findProcessByPid(pid);
        if (callingProcess == null) {
            return SandboxPackageManagerService.get().getAppId(packageName);
        }
        return SandboxUserHandle.getAppId(callingProcess.buid);
    }

    public int getUserIdByCallingPid(int callingPid) {
        ProcessRecord callingProcess = findProcessByPid(callingPid);
        if (callingProcess == null) {
            return 0;
        }
        return callingProcess.userId;
    }

    public ProcessRecord findProcessByPid(int pid) {
        synchronized (processLock) {
            for (ProcessRecord processRecord : pidsSelfLocked) {
                if (pid > 0 && processRecord.pid == pid && isCurrentLiveProcessLocked(processRecord))
                    return processRecord;
            }
            return null;
        }
    }

    private static String getProcessName(Context context, int pid) {
        String processName = null;
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningAppProcessInfo info : am.getRunningAppProcesses()) {
            if (info.pid == pid) {
                processName = info.processName;
                break;
            }
        }
        if (processName == null) {
            throw new RuntimeException("processName = null");
        }
        return processName;
    }

    public static int getPid(Context context, String processName) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> runningAppProcesses = manager.getRunningAppProcesses();
            for (ActivityManager.RunningAppProcessInfo runningAppProcess : runningAppProcesses) {
                if (runningAppProcess.processName.equals(processName)) {
                    return runningAppProcess.pid;
                }
            }
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return -1;
    }

    private static void createProc(ProcessRecord record) {
        File cmdline = new File(SandboxEnvironment.getProcDir(record.bpid), "cmdline");
        try {
            FileUtils.writeToFile(record.processName.getBytes(), cmdline);
        } catch (IOException ignored) {
        }
    }

    private static void removeProc(ProcessRecord record) {
        FileUtils.deleteDir(SandboxEnvironment.getProcDir(record.bpid));
    }

    @Override
    public void systemReady() {
        FileUtils.deleteDir(SandboxEnvironment.getProcDir());
    }
}
