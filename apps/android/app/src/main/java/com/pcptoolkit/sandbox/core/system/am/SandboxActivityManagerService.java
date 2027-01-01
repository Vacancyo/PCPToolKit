package com.pcptoolkit.sandbox.core.system.am;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.system.SandboxProcessManagerService;
import com.pcptoolkit.sandbox.core.system.ISystemService;
import com.pcptoolkit.sandbox.core.system.ProcessRecord;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.entity.AppConfig;
import com.pcptoolkit.sandbox.entity.UnbindRecord;
import com.pcptoolkit.sandbox.entity.am.PendingResultData;
import com.pcptoolkit.sandbox.entity.am.ReceiverData;
import com.pcptoolkit.sandbox.entity.am.RunningAppProcessInfo;
import com.pcptoolkit.sandbox.entity.am.RunningServiceInfo;
import com.pcptoolkit.sandbox.utils.Slog;

import static android.content.pm.PackageManager.GET_META_DATA;


public class SandboxActivityManagerService extends ISandboxActivityManagerService.Stub implements ISystemService {
    public static final String TAG = "SandboxActivityManagerService";
    private static final SandboxActivityManagerService INSTANCE = new SandboxActivityManagerService();
    private final Map<Integer, UserSpace> userSpace = new HashMap<>();
    private final SandboxPackageManagerService pms = SandboxPackageManagerService.get();
    private final BroadcastManager broadcastManager;

    public static SandboxActivityManagerService get() {
        return INSTANCE;
    }

    public SandboxActivityManagerService() {
        broadcastManager = BroadcastManager.startSystem(this, pms);
    }

    @Override
    public void setGameSpeed(float speed) {
        SandboxProcessManagerService.get().setGameSpeed(speed);
    }

    @Override
    public ComponentName startService(Intent intent, String resolvedType, boolean requireForeground, int userId) {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        return userSpace.activeServices.startService(intent, resolvedType, requireForeground, userId);
    }

    @Override
    public IBinder acquireContentProviderClient(ProviderInfo providerInfo) throws RemoteException {
        int callingPid = Binder.getCallingPid();
        ProcessRecord processRecord = SandboxProcessManagerService.get().startProcessLocked(providerInfo.packageName,
                providerInfo.processName,
                SandboxProcessManagerService.get().getUserIdByCallingPid(callingPid),
                -1,
                Binder.getCallingPid());
        if (processRecord == null) {
            throw new RuntimeException("Unable to create process " + providerInfo.name);
        }
        try {
            return processRecord.bActivityThread.acquireContentProviderClient(providerInfo);
        } catch (Throwable t) {
            t.printStackTrace();
            return null;
        }
    }

    @Override
    public Intent sendBroadcast(Intent intent, String resolvedType, int userId) throws RemoteException {
        List<ResolveInfo> resolves = SandboxPackageManagerService.get().queryBroadcastReceivers(intent, GET_META_DATA, resolvedType, userId);

        if (resolves != null) {
            for (ResolveInfo resolve : resolves) {
                if (resolve == null || resolve.activityInfo == null) {
                    continue;
                }
                ProcessRecord processRecord = SandboxProcessManagerService.get().findProcessRecord(
                        resolve.activityInfo.packageName,
                        resolve.activityInfo.processName,
                        userId
                );
            if (processRecord == null) {
                continue;
            }
            try {
                processRecord.bActivityThread.bindApplication();
            } catch (RemoteException e) {
                e.printStackTrace();
            }
            }
        }
        Intent shadow = new Intent();
        shadow.setPackage(SandboxEngine.getHostPkg());
        shadow.setComponent(null);
        shadow.setAction(intent.getAction());
        return shadow;
    }

    @Override
    public IBinder peekService(Intent intent, String resolvedType, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        return userSpace.activeServices.peekService(intent, resolvedType, userId);
    }

    @Override
    public void onActivityCreated(int taskId, IBinder token, IBinder activityRecord) throws RemoteException {
        int callingPid = Binder.getCallingPid();
        ProcessRecord process = SandboxProcessManagerService.get().findProcessByPid(callingPid);
        if (process == null) {
            return;
        }
        ActivityRecord record = (ActivityRecord) activityRecord;
        UserSpace userSpace = getOrCreateSpaceLocked(process.userId);
        synchronized (userSpace.stack) {
            userSpace.stack.onActivityCreated(process, taskId, token, record);
        }
    }

    @Override
    public void onActivityResumed(IBinder token) throws RemoteException {
        int callingPid = Binder.getCallingPid();
        ProcessRecord process = SandboxProcessManagerService.get().findProcessByPid(callingPid);
        if (process == null) {
            return;
        }
        UserSpace userSpace = getOrCreateSpaceLocked(process.userId);
        synchronized (userSpace.stack) {
            userSpace.stack.onActivityResumed(process.userId, token);
        }
    }

    @Override
    public void onActivityDestroyed(IBinder token) throws RemoteException {
        int callingPid = Binder.getCallingPid();
        ProcessRecord process = SandboxProcessManagerService.get().findProcessByPid(callingPid);
        if (process == null) {
            return;
        }
        UserSpace userSpace = getOrCreateSpaceLocked(process.userId);
        synchronized (userSpace.stack) {
            userSpace.stack.onActivityDestroyed(process.userId, token);
        }
    }

    @Override
    public void onFinishActivity(IBinder token) throws RemoteException {
        int callingPid = Binder.getCallingPid();
        ProcessRecord process = SandboxProcessManagerService.get().findProcessByPid(callingPid);
        if (process == null) {
            return;
        }
        UserSpace userSpace = getOrCreateSpaceLocked(process.userId);
        synchronized (userSpace.stack) {
            userSpace.stack.onFinishActivity(process.userId, token);
        }
    }

    @Override
    public RunningAppProcessInfo getRunningAppProcesses(String callerPackage, int userId) throws RemoteException {
        ActivityManager manager = (ActivityManager)
                SandboxEngine.getContext().getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.RunningAppProcessInfo> runningAppProcesses = manager.getRunningAppProcesses();
        Map<Integer, ActivityManager.RunningAppProcessInfo> runningProcessMap = new HashMap<>();
        if (runningAppProcesses == null) return new RunningAppProcessInfo();
        for (ActivityManager.RunningAppProcessInfo runningProcess : runningAppProcesses) {
            runningProcessMap.put(runningProcess.pid, runningProcess);
        }
        List<ProcessRecord> packageProcessAsUser = SandboxProcessManagerService.get().getPackageProcessAsUser(callerPackage, userId);

        RunningAppProcessInfo appProcessInfo = new RunningAppProcessInfo();
        for (ProcessRecord processRecord : packageProcessAsUser) {
            ActivityManager.RunningAppProcessInfo runningAppProcessInfo = runningProcessMap.get(processRecord.pid);
            if (runningAppProcessInfo != null) {
                runningAppProcessInfo.processName = processRecord.processName;
                appProcessInfo.appProcessInfoList.add(runningAppProcessInfo);
            }
        }
        return appProcessInfo;
    }

    @Override
    public RunningServiceInfo getRunningServices(String callerPackage, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        return userSpace.activeServices.getRunningServiceInfo(callerPackage, userId);
    }

    @Override
    public void scheduleBroadcastReceiver(Intent intent, PendingResultData pendingResultData, int userId) throws RemoteException {
        List<ResolveInfo> resolves = SandboxPackageManagerService.get().queryBroadcastReceivers(intent, GET_META_DATA, null, userId);

        if (resolves == null || resolves.isEmpty()) {
            pendingResultData.build().finish();
            Slog.d(TAG, "scheduleBroadcastReceiver empty");
            return;
        }
        broadcastManager.sendBroadcast(pendingResultData);
        boolean delivered = false;
        for (ResolveInfo resolve : resolves) {
            if (resolve == null || resolve.activityInfo == null) continue;
            ProcessRecord processRecord = SandboxProcessManagerService.get().findProcessRecord(
                    resolve.activityInfo.packageName, resolve.activityInfo.processName, userId);
            if (processRecord == null) continue;
            ReceiverData data = new ReceiverData();
            data.intent = intent;
            data.activityInfo = resolve.activityInfo;
            data.data = pendingResultData;
            try {
                var thread = processRecord.bActivityThread;
                if (thread == null) continue;
                thread.scheduleReceiver(data);
                delivered = true;
            } catch (RemoteException | RuntimeException error) {
                Slog.w(TAG, "Broadcast target unavailable", error);
            }
        }
        if (!delivered) broadcastManager.finishUndelivered(pendingResultData);
    }

    @Override
    public void finishBroadcast(PendingResultData data) throws RemoteException {
        broadcastManager.finishBroadcast(data);
    }

    @Override
    public String getCallingPackage(IBinder token, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        synchronized (userSpace.stack) {
            return userSpace.stack.getCallingPackage(token, userId);
        }
    }

    @Override
    public ComponentName getCallingActivity(IBinder token, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        synchronized (userSpace.stack) {
            return userSpace.stack.getCallingActivity(token, userId);
        }
    }

    @Override
    public void getIntentSender(IBinder target, String packageName, int uid, int userId) {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        synchronized (userSpace.intentSenderRecords) {
            PendingIntentRecord record = new PendingIntentRecord();
            record.uid = uid;
            record.packageName = packageName;
            userSpace.intentSenderRecords.put(target, record);
        }
    }

    @Override
    public String getPackageForIntentSender(IBinder target, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        synchronized (userSpace.intentSenderRecords) {
            PendingIntentRecord record = userSpace.intentSenderRecords.get(target);
            if (record != null) {
                return record.packageName;
            }
        }
        return null;
    }

    @Override
    public int getUidForIntentSender(IBinder target, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        synchronized (userSpace.intentSenderRecords) {
            PendingIntentRecord record = userSpace.intentSenderRecords.get(target);
            if (record != null) {
                return record.uid;
            }
        }
        return -1;
    }

    @Override
    public void onStartCommand(Intent intent, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        userSpace.activeServices.onStartCommand(intent, userId);
    }

    @Override
    public UnbindRecord onServiceUnbind(Intent proxyIntent, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        return userSpace.activeServices.onServiceUnbind(proxyIntent, userId);
    }

    @Override
    public void onServiceDestroy(Intent proxyIntent, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        userSpace.activeServices.onServiceDestroy(proxyIntent, userId);
    }

    @Override
    public int stopService(Intent intent, String resolvedType, int userId) {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        return userSpace.activeServices.stopService(intent, resolvedType, userId);
    }

    @Override
    public Intent bindService(Intent service, IBinder binder, String resolvedType, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        return userSpace.activeServices.bindService(service, binder, resolvedType, userId);
    }

    @Override
    public void unbindService(IBinder binder, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        userSpace.activeServices.unbindService(binder, userId);
    }

    @Override
    public void stopServiceToken(ComponentName className, IBinder token, int userId) throws RemoteException {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        userSpace.activeServices.stopServiceToken(className, token, userId);
    }

    @Override
    public AppConfig initProcess(String packageName, String processName, int userId) throws RemoteException {
        ProcessRecord processRecord = SandboxProcessManagerService.get().startProcessLocked(packageName, processName, userId, -1, Binder.getCallingPid());
        if (processRecord == null)
            return null;
        return processRecord.getClientConfig();
    }

    @Override
    public void restartProcess(String packageName, String processName, int userId) throws RemoteException {
        SandboxProcessManagerService.get().restartAppProcess(packageName, processName, userId);
    }

    @Override
    public void startActivity(Intent intent, int userId) {
        UserSpace userSpace = getOrCreateSpaceLocked(userId);
        synchronized (userSpace.stack) {
            // Only the host launcher uses this recovery path. Guest activity
            // launches go through startActivityAms/startActivities.
            if (intent != null && Intent.ACTION_MAIN.equals(intent.getAction())
                    && (intent.hasCategory(Intent.CATEGORY_LAUNCHER) || intent.hasCategory(Intent.CATEGORY_INFO))
                    && Binder.getCallingPid() == SandboxProcessManagerService.getPid(
                            SandboxEngine.getContext(), SandboxEngine.getHostPkg())) {
                userSpace.stack.startHostLaunchLocked(userId, intent);
            } else {
                userSpace.stack.startActivityLocked(userId, intent, null, null, null, -1, -1, null);
            }
        }
    }

    @Override
    public int startActivityAms(int userId, Intent intent, String resolvedType, IBinder resultTo, String resultWho, int requestCode, int flags, Bundle options) throws RemoteException {
        UserSpace space = getOrCreateSpaceLocked(userId);
        synchronized (space.stack) {
            return space.stack.startActivityLocked(userId, intent, resolvedType, resultTo, resultWho, requestCode, flags, options);
        }
    }

    @Override
    public int startActivities(int userId, Intent[] intent, String[] resolvedType, IBinder resultTo, Bundle options) throws RemoteException {
        UserSpace space = getOrCreateSpaceLocked(userId);
        synchronized (space.stack) {
            return space.stack.startActivitiesLocked(userId, intent, resolvedType, resultTo, options);
        }
    }

    @Override
    public int queryGameTaskState(String packageName, int userId) {
        UserSpace space = getOrCreateSpaceLocked(userId);
        synchronized (space.stack) {
            return space.stack.queryGameTaskStateLocked(packageName, userId);
        }
    }

    @Override
    public int bringGameTaskToFront(String packageName, int userId) {
        UserSpace space = getOrCreateSpaceLocked(userId);
        synchronized (space.stack) {
            return space.stack.bringGameTaskToFrontLocked(packageName, userId);
        }
    }

    /**
     * @brief 由进程管理器在释放 process lock 后调用，避免 process -> stack 反向加锁。
     */
    public void onVirtualProcessDied(ProcessRecord dead) {
        if (dead == null) return;
        try {
            SandboxJobManagerService.get().onProcessDied(dead);
        } catch (RuntimeException error) {
            Slog.w(TAG, "Job cleanup failed", error);
        }
        UserSpace space;
        synchronized (userSpace) {
            space = userSpace.get(dead.userId);
        }
        if (space == null) return;
        synchronized (space.stack) {
            space.stack.onProcessDied(dead);
        }
        space.activeServices.onProcessDied(dead);
    }

    private UserSpace getOrCreateSpaceLocked(int userId) {
        synchronized (userSpace) {
            UserSpace userSpace = this.userSpace.get(userId);
            if (userSpace != null)
                return userSpace;
            userSpace = new UserSpace();
            this.userSpace.put(userId, userSpace);
            return userSpace;
        }
    }

    @Override
    public void systemReady() {
        broadcastManager.startup();
    }
}
