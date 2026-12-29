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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.IBActivityThread;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.notification.SandboxNotificationManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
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

    public static SandboxProcessManagerService sBProcessManagerService = new SandboxProcessManagerService();
    private final Map<Integer, Map<String, ProcessRecord>> mProcessMap = new HashMap<>();
    private final List<ProcessRecord> mPidsSelfLocked = new ArrayList<>();
    private final Object mProcessLock = new Object();

    public static SandboxProcessManagerService get() {
        return sBProcessManagerService;
    }

    public void setGameSpeed(float speed) {
        synchronized (mProcessLock) {
            for (ProcessRecord record : mPidsSelfLocked) {
                if (record.bActivityThread == null) {
                    continue;
                }
                try {
                    record.bActivityThread.setGameSpeed(speed);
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
        ApplicationInfo info = SandboxPackageManagerService.get().getApplicationInfo(packageName, 0, userId);
        if (info == null)
            return null;
        ProcessRecord app;
        int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
        synchronized (mProcessLock) {
            Map<String, ProcessRecord> bProcess = mProcessMap.get(buid);

            if (bProcess == null) {
                bProcess = new HashMap<>();
                mProcessMap.put(buid, bProcess);
            }
            if (bpid == -1) {
                app = bProcess.get(processName);
                if (app != null) {
                    if (isCurrentLiveProcessLocked(app)) {
                        return app;
                    }
                    detachProcessLocked(app);
                }
                bpid = getUsingBPidL();
                Slog.d(TAG, "init bUid = " + buid + ", bPid = " + bpid);
            }
            if (bpid == -1) {
                throw new RuntimeException("No processes available");
            }
            ProcessRecord sameName = bProcess.get(processName);
            if (sameName != null) {
                detachProcessLocked(sameName);
            }
            ProcessRecord sameSlot = findRecordByBpidLocked(bpid);
            if (sameSlot != null) {
                detachProcessLocked(sameSlot);
            }
            app = new ProcessRecord(info, processName);
            app.uid = Process.myUid();
            app.bpid = bpid;
            app.buid = SandboxPackageManagerService.get().getAppId(packageName);
            app.callingBUid = getSandboxUidByPidOrPackageName(callingPid, packageName);
            app.userId = userId;

            bProcess.put(processName, app);
            mPidsSelfLocked.add(app);
            mProcessMap.put(buid, bProcess);
            if (!initAppProcessL(app)) {
                detachProcessLocked(app);
                app = null;
            } else {
                app.pid = getPid(SandboxEngine.getContext(), ProxyManifest.getProcessName(app.bpid));
            }
        }
        return app;
    }

    private int processKey(ProcessRecord record) {
        return SandboxUserHandle.getUid(record.userId, record.buid);
    }

    private boolean isCurrentRegisteredLocked(ProcessRecord record) {
        if (record == null) return false;
        Map<String, ProcessRecord> byName = mProcessMap.get(processKey(record));
        return byName != null && byName.get(record.processName) == record;
    }

    private boolean isCurrentLiveProcessLocked(ProcessRecord record) {
        if (record == null || record.dead || !record.attached || !isCurrentRegisteredLocked(record)) {
            return false;
        }
        IBActivityThread thread = record.bActivityThread;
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
        synchronized (mProcessLock) {
            return isCurrentLiveProcessLocked(record);
        }
    }

    /** 指定虚拟包/用户是否仍有当前有效的 app client。 */
    public boolean hasLivePackageProcess(String packageName, int userId) {
        synchronized (mProcessLock) {
            int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> byName = mProcessMap.get(buid);
            if (byName == null) return false;
            for (ProcessRecord record : byName.values()) {
                if (isCurrentLiveProcessLocked(record)) return true;
            }
            return false;
        }
    }

    private ProcessRecord findRecordByBpidLocked(int bpid) {
        for (ProcessRecord record : mPidsSelfLocked) {
            if (record.bpid == bpid && !record.dead) return record;
        }
        return null;
    }

    private boolean hasLiveRecordUsingBpidLocked(int bpid) {
        for (ProcessRecord record : mPidsSelfLocked) {
            if (record.bpid == bpid && isCurrentLiveProcessLocked(record)) return true;
        }
        return false;
    }

    private boolean hasLiveRecordForPackageLocked(String packageName, int userId) {
        for (ProcessRecord record : mPidsSelfLocked) {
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
        Map<String, ProcessRecord> byName = mProcessMap.get(key);
        if (byName != null && byName.get(record.processName) == record) {
            byName.remove(record.processName);
            if (byName.isEmpty()) mProcessMap.remove(key);
        }
        mPidsSelfLocked.remove(record);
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
        record.initLock.open();
        return wasCurrent;
    }

    private int getUsingBPidL() {
        ActivityManager manager = (ActivityManager) SandboxEngine.getContext().getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> runningAppProcesses = manager.getRunningAppProcesses();
        Set<Integer> usingPs = new HashSet<>();
        for (ActivityManager.RunningAppProcessInfo runningAppProcess : runningAppProcesses) {
            int i = parseBPid(runningAppProcess.processName);
            usingPs.add(i);
        }
        for (int i = 0; i < ProxyManifest.FREE_COUNT; i++) {
            if (usingPs.contains(i)) {
                continue;
            }
            return i;
        }
        return -1;
    }

    public void restartAppProcess(String packageName, String processName, int userId) {
        synchronized (mProcessLock) {
            int callingUid = Binder.getCallingUid();
            int callingPid = Binder.getCallingPid();
            ProcessRecord app = findProcessByPid(callingPid);;
            if (app == null) {
                String stubProcessName = getProcessName(SandboxEngine.getContext(), callingPid);
                int bpid = parseBPid(stubProcessName);
                startProcessLocked(packageName, processName, userId, bpid, callingPid);
            }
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

    private boolean initAppProcessL(ProcessRecord record) {
        Log.d(TAG, "initProcess: " + record.processName);
        AppConfig appConfig = record.getClientConfig();
        Bundle bundle = new Bundle();
        bundle.putParcelable(AppConfig.KEY, appConfig);
        Bundle init = ProviderCall.callSafely(record.getProviderAuthority(), "_Black_|_init_process_", null, bundle);
        IBinder appThread = BundleCompat.getBinder(init, "_Black_|_client_");
        if (appThread == null || !appThread.isBinderAlive()) {
            return false;
        }
        if (!attachClientL(record, appThread)) {
            return false;
        }

        createProc(record);
        return true;
    }

    private boolean attachClientL(final ProcessRecord app, final IBinder appThread) {
        IBActivityThread activityThread = IBActivityThread.Stub.asInterface(appThread);
        if (activityThread == null) {
            return false;
        }
        IBinder.DeathRecipient recipient = new IBinder.DeathRecipient() {
            @Override
            public void binderDied() {
                Log.d(TAG, "App Died: " + app.processName);
                onProcessDie(app);
            }
        };
        try {
            appThread.linkToDeath(recipient, 0);
        } catch (RemoteException e) {
            Slog.w(TAG, "Unable to link death for " + app.processName, e);
            return false;
        }
        app.clientBinder = appThread;
        app.deathRecipient = recipient;
        app.bActivityThread = activityThread;
        try {
            app.appThread = ApplicationThreadCompat.asInterface(activityThread.getActivityThread());
        } catch (RemoteException e) {
            e.printStackTrace();
            try {
                appThread.unlinkToDeath(recipient, 0);
            } catch (Throwable ignored) {
            }
            app.clientBinder = null;
            app.deathRecipient = null;
            app.bActivityThread = null;
            return false;
        }
        app.attached = true;
        app.dead = false;
        app.initLock.open();
        return true;
    }

    public void onProcessDie(ProcessRecord record) {
        if (record == null) return;
        boolean cleanupPackage;
        boolean cleanupProc;
        synchronized (mProcessLock) {
            detachProcessLocked(record);
            cleanupPackage = !hasLiveRecordForPackageLocked(record.getPackageName(), record.userId);
            cleanupProc = !hasLiveRecordUsingBpidLocked(record.bpid);
        }
        if (cleanupProc) {
            removeProc(record);
        }
        if (cleanupPackage) {
            SandboxNotificationManagerService.get().deletePackageNotification(record.getPackageName(), record.userId);
        }
        // 释放 process lock 后再进入 stack 锁，保持 stack -> process 的单向锁序。
        SandboxActivityManagerService.get().onVirtualProcessDied(record);
    }

    public ProcessRecord findProcessRecord(String packageName, String processName, int userId) {
        synchronized (mProcessLock) {
            int appId = SandboxPackageManagerService.get().getAppId(packageName);
            int buid = SandboxUserHandle.getUid(userId, appId);
            Map<String, ProcessRecord> processRecordMap = mProcessMap.get(buid);
            if (processRecordMap == null)
                return null;
            ProcessRecord record = processRecordMap.get(processName);
            return isCurrentLiveProcessLocked(record) ? record : null;
        }
    }

    public void killAllByPackageName(String packageName) {
        List<ProcessRecord> dead = new ArrayList<>();
        synchronized (mProcessLock) {
            int appId = SandboxPackageManagerService.get().getAppId(packageName);
            List<ProcessRecord> snapshot = new ArrayList<>(mPidsSelfLocked);
            for (ProcessRecord processRecord : snapshot) {
                int appId1 = SandboxUserHandle.getAppId(processRecord.buid);
                if (appId == appId1) {
                    if (detachProcessLocked(processRecord)) dead.add(processRecord);
                }
            }
        }
        notifyKilled(dead);
    }

    public void killPackageAsUser(String packageName, int userId) {
        List<ProcessRecord> dead = new ArrayList<>();
        synchronized (mProcessLock) {
            int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> process = mProcessMap.get(buid);
            if (process == null)
                return;
            for (ProcessRecord value : new ArrayList<>(process.values())) {
                if (detachProcessLocked(value)) dead.add(value);
            }
        }
        notifyKilled(dead);
    }

    private void notifyKilled(List<ProcessRecord> dead) {
        for (ProcessRecord record : dead) {
            record.kill();
            SandboxActivityManagerService.get().onVirtualProcessDied(record);
        }
    }

    public List<ProcessRecord> getPackageProcessAsUser(String packageName, int userId) {
        synchronized (mProcessLock) {
            int buid = SandboxUserHandle.getUid(userId, SandboxPackageManagerService.get().getAppId(packageName));
            Map<String, ProcessRecord> process = mProcessMap.get(buid);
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
        synchronized (mProcessLock) {
            for (ProcessRecord processRecord : mPidsSelfLocked) {
                if (processRecord.pid == pid)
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
