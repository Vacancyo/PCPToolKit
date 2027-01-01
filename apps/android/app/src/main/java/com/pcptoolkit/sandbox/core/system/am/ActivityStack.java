package com.pcptoolkit.sandbox.core.system.am;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;
import android.os.Message;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityManagerNative;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManager;
import com.pcptoolkit.sandbox.mirror.com.android.internal.MirrorRstyleable;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.system.SandboxProcessManagerService;
import com.pcptoolkit.sandbox.core.system.ProcessRecord;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.core.system.pm.PackageManagerCompat;
import com.pcptoolkit.sandbox.proxy.ProxyActivity;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.proxy.record.ProxyActivityRecord;
import com.pcptoolkit.sandbox.utils.ComponentUtils;
import com.pcptoolkit.sandbox.utils.IntentSanitizer;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.ActivityManagerCompat;

import static android.content.pm.PackageManager.GET_ACTIVITIES;


@SuppressWarnings({"deprecation", "unchecked"})
public class ActivityStack {
    public static final String TAG = "ActivityStack";

    private final ActivityManager ams;
    private final Map<Integer, TaskRecord> tasks = new LinkedHashMap<>();
    private final Set<ActivityRecord> launchingActivities = new HashSet<>();

    public static final int LAUNCH_TIME_OUT = 0;
    public static final long LAUNCH_TIMEOUT_MS = 15_000L;
    private final Handler handler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            switch (msg.what) {
                case LAUNCH_TIME_OUT:
                    ActivityRecord record = (ActivityRecord) msg.obj;
                    if (record != null) {
                        synchronized (launchingActivities) {
                            if (launchingActivities.remove(record)) record.finished = true;
                        }
                    }
                    break;
                default:
                    break;
            }
        }
    };

    public ActivityStack() {
        ams = (ActivityManager) SandboxEngine.getContext().getSystemService(Context.ACTIVITY_SERVICE);
    }

    public boolean containsFlag(Intent intent, int flag) {
        return (intent.getFlags() & flag) != 0;
    }

    public int startActivitiesLocked(int userId, Intent[] intents, String[] resolvedTypes, IBinder resultTo, Bundle options) {
        if (intents == null) {
            throw new NullPointerException("intents is null");
        }
        if (resolvedTypes == null) {
            throw new NullPointerException("resolvedTypes is null");
        }
        if (intents.length != resolvedTypes.length) {
            throw new IllegalArgumentException("intents are length different than resolvedTypes");
        }
        for (int i = 0; i < intents.length; i++) {
            startActivityLocked(userId, intents[i], resolvedTypes[i], resultTo, null, -1, 0, options);
        }
        return 0;
    }

    // Recheck at actual dispatch (the host splash runs asynchronously).
    // A process without a returnable task is not a resumable game session.
    public void startHostLaunchLocked(int userId, Intent intent) {
        String packageName = intent.getComponent() != null
                ? intent.getComponent().getPackageName() : intent.getPackage();
        int state = queryGameTaskStateLocked(packageName, userId);
        switch (GameTaskLiveness.hostLaunchAction(state)) {
            case RETURN:
                if (bringGameTaskToFrontLocked(packageName, userId) == BringGameTaskCode.MOVED) return;
                throw new IllegalStateException("Game task changed during launch");
            case WAIT:
                return;
            case RESTART:
                if (!SandboxProcessManagerService.get().retirePackageForColdLaunch(packageName, userId)) {
                    throw new IllegalStateException("Previous game process has not stopped");
                }
                break;
            case START:
                break;
            default:
                throw new IllegalStateException("Cannot verify game task state");
        }
        Slog.d(TAG, "Cold launch " + packageName + ", previous state=" + state);
        startActivityLocked(userId, intent, null, null, null, -1, -1, null);
    }

    public int startActivityLocked(int userId, Intent intent, String resolvedType, IBinder resultTo, String resultWho, int requestCode, int flags, Bundle options) {
        synchronized (tasks) {
            synchronizeTasks();
            pruneDeadActivitiesLocked();
            pruneExpiredLaunchingLocked();
        }

        ResolveInfo resolveInfo = SandboxPackageManagerService.get().resolveActivity(intent, GET_ACTIVITIES, resolvedType, userId);
        if (resolveInfo == null || resolveInfo.activityInfo == null) {
            return 0;
        }
        Log.d(TAG, "startActivityLocked : " + resolveInfo.activityInfo);
        ActivityInfo activityInfo = resolveInfo.activityInfo;

        ActivityRecord sourceRecord = findActivityRecordByToken(userId, resultTo);
        if (sourceRecord == null) {
            resultTo = null;
        }
        TaskRecord sourceTask = null;
        if (sourceRecord != null) {
            sourceTask = sourceRecord.task;
        }

        String taskAffinity = ComponentUtils.getTaskAffinity(activityInfo);

        int launchModeFlags = 0;
        boolean singleTop = containsFlag(intent, Intent.FLAG_ACTIVITY_SINGLE_TOP) || activityInfo.launchMode == ActivityInfo.LAUNCH_SINGLE_TOP;
        boolean newTask = containsFlag(intent, Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean clearTop = containsFlag(intent, Intent.FLAG_ACTIVITY_CLEAR_TOP);
        boolean clearTask = containsFlag(intent, Intent.FLAG_ACTIVITY_CLEAR_TASK);

        TaskRecord taskRecord = null;
        switch (activityInfo.launchMode) {
            case ActivityInfo.LAUNCH_SINGLE_TOP:
            case ActivityInfo.LAUNCH_MULTIPLE:
            case ActivityInfo.LAUNCH_SINGLE_TASK:
                taskRecord = findTaskRecordByTaskAffinityLocked(userId, taskAffinity);
                if (taskRecord == null && !newTask) {
                    taskRecord = sourceTask;
                }
                break;
            case ActivityInfo.LAUNCH_SINGLE_INSTANCE:
                taskRecord = findTaskRecordByTaskAffinityLocked(userId, taskAffinity);
                break;
        }

        
        if (taskRecord == null || taskRecord.needNewTask()
                || !isLiveActivity(taskRecord.getTopActivityRecord())) {
            return startActivityInNewTaskLocked(userId, intent, activityInfo, resultTo, launchModeFlags);
        }
        
        ams.moveTaskToFront(taskRecord.id, 0);

        boolean notStartToFront = false;
        if (clearTop || singleTop || clearTask) {
            notStartToFront = true;
        }

        boolean startTaskToFront = !notStartToFront
                && ComponentUtils.intentFilterEquals(taskRecord.rootIntent, intent)
                && taskRecord.rootIntent.getFlags() == intent.getFlags();

        if (startTaskToFront)
            return 0;

        ActivityRecord topActivityRecord = taskRecord.getTopActivityRecord();
        if (topActivityRecord == null) {
            return startActivityInNewTaskLocked(userId, intent, activityInfo, resultTo, launchModeFlags);
        }
        ActivityRecord targetActivityRecord = findActivityRecordByComponentName(userId, ComponentUtils.toComponentName(activityInfo));
        ActivityRecord newIntentRecord = null;
        boolean ignore = false;

        if (clearTop) {
            if (targetActivityRecord != null) {
                
                synchronized (targetActivityRecord.task.activities) {
                    for (int i = targetActivityRecord.task.activities.size() - 1; i >= 0; i--) {
                        ActivityRecord next = targetActivityRecord.task.activities.get(i);
                        if (next != targetActivityRecord) {
                            next.finished = true;
                            Log.d(TAG, "makerFinish: " + next.component.toString());
                        } else {
                            if (singleTop) {
                                newIntentRecord = targetActivityRecord;
                            } else {
                                
                                targetActivityRecord.finished = true;
                            }
                            break;
                        }
                    }
                }
            }
        }

        if (singleTop && !clearTop) {
            if (ComponentUtils.intentFilterEquals(topActivityRecord.intent, intent)) {
                newIntentRecord = topActivityRecord;
            } else {
                synchronized (launchingActivities) {
                    for (ActivityRecord launchingActivity : launchingActivities) {
                        if (!launchingActivity.finished && launchingActivity.component.equals(intent.getComponent())) {
                            
                            ignore = true;
                        }
                    }
                }
            }
        }

        if (activityInfo.launchMode == ActivityInfo.LAUNCH_SINGLE_TASK && !clearTop) {
            if (ComponentUtils.intentFilterEquals(topActivityRecord.intent, intent)) {
                newIntentRecord = topActivityRecord;
            } else {
                ActivityRecord record = findActivityRecordByComponentName(userId, ComponentUtils.toComponentName(activityInfo));
                if (record != null) {
                    
                    newIntentRecord = record;
                    
                    synchronized (taskRecord.activities) {
                        for (int i = taskRecord.activities.size() - 1; i >= 0; i--) {
                            ActivityRecord next = taskRecord.activities.get(i);
                            if (next != record) {
                                next.finished = true;
                            } else {
                                break;
                            }
                        }
                    }
                }
            }
        }

        if (activityInfo.launchMode == ActivityInfo.LAUNCH_SINGLE_INSTANCE) {
            newIntentRecord = topActivityRecord;
        }

        
        if (clearTask && newTask) {
            for (ActivityRecord activity : taskRecord.activities) {
                activity.finished = true;
            }
            finishAllActivity(userId);
        }
        

        if (newIntentRecord != null) {
            
            deliverNewIntentLocked(newIntentRecord, intent);
            return 0;
        } else if (ignore) {
            return 0;
        }

        if (resultTo == null) {
            ActivityRecord top = taskRecord.getTopActivityRecord();
            if (top != null) {
                resultTo = top.token;
            }
        } else if (sourceTask != null) {
            ActivityRecord top = sourceTask.getTopActivityRecord();
            if (top != null) {
                resultTo = top.token;
            }
        }
        return startActivityInSourceTask(intent,
                resolvedType, resultTo, resultWho, requestCode, flags, options, userId, topActivityRecord, activityInfo, launchModeFlags);
    }

    private void deliverNewIntentLocked(ActivityRecord activityRecord, Intent intent) {
        try {
            activityRecord.processRecord.bActivityThread.handleNewIntent(activityRecord.token, intent);
        } catch (RemoteException e) {
            activityRecord.finished = true;
            e.printStackTrace();
        }
    }

    private Intent startActivityProcess(int userId, Intent intent, ActivityInfo
            info, ActivityRecord record) {
        ProxyActivityRecord stubRecord = new ProxyActivityRecord(userId, info, intent, record);
        ProcessRecord targetApp = SandboxProcessManagerService.get().startProcessLocked(info.packageName, info.processName, userId, -1, Binder.getCallingPid());
        if (targetApp == null) {
            throw new RuntimeException("Unable to create process, name:" + info.name);
        }
        record.processRecord = targetApp;
        return getStartStubActivityIntentInner(intent, targetApp.bpid, userId, stubRecord, info);
    }

    private int startActivityInNewTaskLocked(int userId, Intent intent, ActivityInfo
            activityInfo, IBinder resultTo, int launchMode) {
        if (hasPendingLaunchLocked(activityInfo.packageName, activityInfo.name, userId)) {
            return 0;
        }
        ActivityRecord record = newActivityRecord(intent, activityInfo, resultTo, userId);
        Intent shadow;
        try {
            shadow = startActivityProcess(userId, intent, activityInfo, record);
        } catch (RuntimeException error) {
            removeLaunching(record);
            record.finished = true;
            throw error;
        }

        shadow.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        shadow.addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT);
        shadow.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        shadow.addFlags(launchMode);

        try {
            SandboxEngine.getContext().startActivity(shadow);
        } catch (RuntimeException error) {
            removeLaunching(record);
            record.finished = true;
            throw error;
        }
        return 0;
    }

    private int startActivityInSourceTask(Intent intent, String resolvedType,
                                          IBinder resultTo, String resultWho, int requestCode, int flags,
                                          Bundle options,
                                          int userId, ActivityRecord sourceRecord, ActivityInfo activityInfo, int launchMode) {
        ActivityRecord selfRecord = newActivityRecord(intent, activityInfo, resultTo, userId);
        Intent shadow;
        try {
            shadow = startActivityProcess(userId, intent, activityInfo, selfRecord);
        } catch (RuntimeException error) {
            removeLaunching(selfRecord);
            selfRecord.finished = true;
            throw error;
        }
        shadow.setAction(UUID.randomUUID().toString());
        shadow.addFlags(launchMode);
        if (resultTo == null) {
            shadow.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return realStartActivityLocked(sourceRecord.processRecord.appThread, shadow, resolvedType, resultTo, resultWho, requestCode, flags, options);
    }

    private int realStartActivityLocked(IInterface appThread, Intent intent, String resolvedType,
                                        IBinder resultTo, String resultWho, int requestCode, int flags,
                                        Bundle options) {
        try {
            flags &= ~ActivityManagerCompat.START_FLAG_DEBUG;
            flags &= ~ActivityManagerCompat.START_FLAG_NATIVE_DEBUGGING;
            flags &= ~ActivityManagerCompat.START_FLAG_TRACK_ALLOCATION;

            MirrorIActivityManager.get(MirrorActivityManagerNative.get().getDefault()).startActivity(appThread, SandboxEngine.getHostPkg(), intent,
                    resolvedType, resultTo, resultWho, requestCode, flags, null, options);
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return 0;
    }

    private ActivityRecord getTopActivityRecord() {
        synchronized (tasks) {
            synchronizeTasks();
        }
        List<TaskRecord> tasks = new LinkedList<>(this.tasks.values());
        if (tasks.isEmpty())
            return null;
        return tasks.get(tasks.size() - 1).getTopActivityRecord();
    }

    private Intent getStartStubActivityIntentInner(Intent intent, int vpid,
                                                   int userId, ProxyActivityRecord target,
                                                   ActivityInfo activityInfo) {
        Intent shadow = new Intent();
        TypedArray typedArray = null;
        try {
            Resources resources = PackageManagerCompat.getResources(SandboxEngine.getContext(), activityInfo.applicationInfo);
            int id;
            if (activityInfo.theme != 0) {
                id = activityInfo.theme;
            } else {
                id = activityInfo.applicationInfo.theme;
            }
            assert resources != null;
            typedArray = resources.newTheme().obtainStyledAttributes(id, MirrorRstyleable.get().Window());
            boolean windowIsTranslucent = typedArray.getBoolean(MirrorRstyleable.get().Window_windowIsTranslucent(), false);
            if (windowIsTranslucent) {
                shadow.setComponent(new ComponentName(SandboxEngine.getHostPkg(), ProxyManifest.transparentProxyActivity(vpid)));
            } else if (isLandscapeOrientation(activityInfo.screenOrientation)) {
                shadow.setComponent(new ComponentName(SandboxEngine.getHostPkg(), ProxyManifest.getLandscapeProxyActivity(vpid)));
            } else {
                shadow.setComponent(new ComponentName(SandboxEngine.getHostPkg(), ProxyManifest.getProxyActivity(vpid)));
            }
            Slog.d(TAG, activityInfo + ", windowIsTranslucent: " + windowIsTranslucent);
        } catch (Throwable e) {
            e.printStackTrace();
            shadow.setComponent(new ComponentName(SandboxEngine.getHostPkg(), ProxyManifest.getProxyActivity(vpid)));
        } finally {
            if (typedArray != null) {
                typedArray.recycle();
            }
        }
        IntentSanitizer.sanitizeClassExtrasForIpc(intent);
        ProxyActivityRecord.saveStub(shadow, intent, target.activityInfo, target.activityRecord, target.userId);
        return shadow;
    }

    private boolean isLandscapeOrientation(int orientation) {
        return orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                || orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                || orientation == ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                || orientation == ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
    }

    private void finishAllActivity(int userId) {
        for (TaskRecord task : tasks.values()) {
            for (ActivityRecord activity : task.activities) {
                if (activity.userId == userId) {
                    if (activity.finished) {
                        try {
                            activity.processRecord.bActivityThread.finishActivity(activity.token);
                        } catch (RemoteException ignored) {
                        }
                    }
                }
            }
        }
    }

    ActivityRecord newActivityRecord(Intent intent, ActivityInfo info, IBinder resultTo,
                                     int userId) {
        ActivityRecord targetRecord = ActivityRecord.create(intent, info, resultTo, userId);
        synchronized (launchingActivities) {
            launchingActivities.add(targetRecord);
            Message obtain = Message.obtain(handler, LAUNCH_TIME_OUT, targetRecord);
            handler.sendMessageDelayed(obtain, LAUNCH_TIMEOUT_MS);
        }
        return targetRecord;
    }

    private void removeLaunching(ActivityRecord record) {
        synchronized (launchingActivities) {
            launchingActivities.remove(record);
            handler.removeMessages(LAUNCH_TIME_OUT, record);
        }
    }

    private ActivityRecord findActivityRecordByComponentName(int userId, ComponentName
            componentName) {
        ActivityRecord record = null;
        for (TaskRecord next : tasks.values()) {
            if (userId == next.userId) {
                for (ActivityRecord activity : next.activities) {
                    if (activity.component.equals(componentName)) {
                        record = activity;
                        break;
                    }
                }
            }
        }
        return record;
    }

    private ActivityRecord findActivityRecordByToken(int userId, IBinder token) {
        ActivityRecord record = null;
        if (token != null) {
            for (TaskRecord next : tasks.values()) {
                if (userId == next.userId) {
                    for (ActivityRecord activity : next.activities) {
                        if (activity.token == token) {
                            record = activity;
                            break;
                        }
                    }
                }
            }
        }
        return record;
    }

    private TaskRecord findTaskRecordByTaskAffinityLocked(int userId, String taskAffinity) {
        synchronized (tasks) {
            for (TaskRecord next : tasks.values()) {
                if (userId == next.userId && next.taskAffinity.equals(taskAffinity))
                    return next;
            }
            return null;
        }
    }

    private TaskRecord findTaskRecordByTokenLocked(int userId, IBinder token) {
        synchronized (tasks) {
            for (TaskRecord next : tasks.values()) {
                if (userId == next.userId) {
                    for (ActivityRecord activity : next.activities) {
                        if (activity.token == token) {
                            return next;
                        }
                    }
                }
            }
            return null;
        }
    }

    public void onActivityCreated(ProcessRecord processRecord, int taskId, IBinder
            token, ActivityRecord record) {
        if (record == null) return;
        removeLaunching(record);
        if (processRecord == null
                || record.finished
                || !SandboxProcessManagerService.get().isCurrentLiveProcess(processRecord)
                || (record.processRecord != null && record.processRecord != processRecord)) {
            record.finished = true;
            return;
        }
        synchronized (tasks) {
            synchronizeTasks();
            TaskRecord taskRecord = tasks.get(taskId);
            if (taskRecord == null) {
                taskRecord = new TaskRecord(taskId, record.userId, ComponentUtils.getTaskAffinity(record.info));
                taskRecord.rootIntent = record.intent;
                tasks.put(taskId, taskRecord);
            }
            record.token = token;
            record.processRecord = processRecord;
            record.task = taskRecord;
            taskRecord.addTopActivity(record);
            Log.d(TAG, "onActivityCreated : " + record.component.toString());
        }
    }

    public void onActivityResumed(int userId, IBinder token) {
        synchronized (tasks) {
            synchronizeTasks();
            ActivityRecord activityRecord = findActivityRecordByToken(userId, token);
            if (activityRecord == null) {
                return;
            }
            Log.d(TAG, "onActivityResumed : " + activityRecord.component.toString());
            activityRecord.task.removeActivity(activityRecord);
            activityRecord.task.addTopActivity(activityRecord);
        }
    }

    public void onActivityDestroyed(int userId, IBinder token) {
        synchronized (tasks) {
            synchronizeTasks();
            ActivityRecord activityRecord = findActivityRecordByToken(userId, token);
            if (activityRecord == null) {
                return;
            }
            activityRecord.finished = true;
            Log.d(TAG, "onActivityDestroyed : " + activityRecord.component.toString());
            activityRecord.task.removeActivity(activityRecord);
        }
    }

    public void onFinishActivity(int userId, IBinder token) {
        synchronized (tasks) {
            synchronizeTasks();
            ActivityRecord activityRecord = findActivityRecordByToken(userId, token);
            if (activityRecord == null) {
                return;
            }
            activityRecord.finished = true;
            Log.d(TAG, "onFinishActivity : " + activityRecord.component.toString());
        }
    }

    /**
     * @brief 进程确认死亡或被主动停止后，精确清理属于该实例的 Activity 与 pending 记录。
     */
    public void onProcessDied(ProcessRecord dead) {
        if (dead == null) return;
        synchronized (tasks) {
            Iterator<Map.Entry<Integer, TaskRecord>> tasks = this.tasks.entrySet().iterator();
            while (tasks.hasNext()) {
                TaskRecord task = tasks.next().getValue();
                Iterator<ActivityRecord> it = task.activities.iterator();
                while (it.hasNext()) {
                    ActivityRecord activity = it.next();
                    if (activity.processRecord == dead) {
                        activity.finished = true;
                        it.remove();
                    }
                }
                if (task.activities.isEmpty()) tasks.remove();
            }
        }
        synchronized (launchingActivities) {
            Iterator<ActivityRecord> it = launchingActivities.iterator();
            while (it.hasNext()) {
                ActivityRecord launching = it.next();
                if (launching.processRecord == dead) {
                    launching.finished = true;
                    it.remove();
                    handler.removeMessages(LAUNCH_TIME_OUT, launching);
                }
            }
        }
    }

    private boolean isLiveActivity(ActivityRecord record) {
        if (record == null) return false;
        ProcessRecord process = record.processRecord;
        return GameTaskLiveness.isLiveActivity(
                record.finished,
                record.token != null,
                process != null,
                record.userId,
                process != null ? process.userId : -1,
                record.info != null,
                record.info != null ? record.info.packageName : null,
                process != null ? process.getPackageName() : null,
                process != null && SandboxProcessManagerService.get().isCurrentLiveProcess(process)
        );
    }

    private void pruneDeadActivitiesLocked() {
        Iterator<Map.Entry<Integer, TaskRecord>> tasks = this.tasks.entrySet().iterator();
        while (tasks.hasNext()) {
            TaskRecord task = tasks.next().getValue();
            Iterator<ActivityRecord> it = task.activities.iterator();
            while (it.hasNext()) {
                ActivityRecord activity = it.next();
                if (activity.finished || !isLiveActivity(activity)) {
                    activity.finished = true;
                    it.remove();
                }
            }
            if (task.activities.isEmpty()) tasks.remove();
        }
    }

    private void pruneExpiredLaunchingLocked() {
        long now = SystemClock.elapsedRealtime();
        synchronized (launchingActivities) {
            Iterator<ActivityRecord> it = launchingActivities.iterator();
            while (it.hasNext()) {
                ActivityRecord launching = it.next();
                boolean deadProcess = launching.processRecord != null
                        && !SandboxProcessManagerService.get().isCurrentLiveProcess(launching.processRecord);
                boolean expired = now - launching.createdAtMillis > LAUNCH_TIMEOUT_MS;
                if (launching.finished || deadProcess || expired) {
                    it.remove();
                    handler.removeMessages(LAUNCH_TIME_OUT, launching);
                    if (launching.token == null) launching.finished = true;
                }
            }
        }
    }

    private boolean hasPendingLaunchLocked(String packageName, String componentName, int userId) {
        synchronized (launchingActivities) {
            for (ActivityRecord launching : launchingActivities) {
                if (!launching.finished
                        && launching.userId == userId
                        && launching.info != null
                        && launching.info.packageName.equals(packageName)
                        && (componentName == null || componentName.equals(launching.info.name))) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasPendingGameLaunchLocked(String packageName, int userId) {
        return hasPendingLaunchLocked(packageName, null, userId);
    }

    private TaskRecord findReturnableGameTaskLocked(String packageName, int userId) {
        List<TaskRecord> ordered = new java.util.ArrayList<>(tasks.values());
        for (int i = ordered.size() - 1; i >= 0; i--) {
            TaskRecord task = ordered.get(i);
            if (task.userId != userId) continue;
            ActivityRecord top = task.getTopActivityRecord();
            if (top != null && GameTaskLiveness.isReturnableTop(
                    isLiveActivity(top),
                    top.userId,
                    userId,
                    top.info != null ? top.info.packageName : null,
                    packageName)) {
                return task;
            }
        }
        return null;
    }

    private boolean verifyOwnedSystemTaskLocked(TaskRecord task, ActivityRecord top) {
        return task != null
                && task.id > 0
                && tasks.get(task.id) == task
                && top != null
                && top.processRecord != null
                && top.processRecord.bpid >= 0;
    }

    // PCP: both polling and foreground recovery use the same fresh task snapshot.
    private boolean refreshGameTasksLocked(String packageName, int userId) {
        if (packageName == null || packageName.isEmpty() || userId < 0 || !synchronizeTasks()) return false;
        pruneDeadActivitiesLocked();
        pruneExpiredLaunchingLocked();
        return true;
    }

    public int queryGameTaskStateLocked(String packageName, int userId) {
        if (!refreshGameTasksLocked(packageName, userId)) return GameTaskStateCode.UNKNOWN;
        if (findReturnableGameTaskLocked(packageName, userId) != null) {
            return GameTaskStateCode.RETURNABLE;
        }
        if (hasPendingGameLaunchLocked(packageName, userId)) {
            return GameTaskStateCode.STARTING;
        }
        if (SandboxProcessManagerService.get().hasLivePackageProcess(packageName, userId)) {
            return GameTaskStateCode.PROCESS_ONLY;
        }
        return GameTaskStateCode.NOT_RUNNING;
    }

    public int bringGameTaskToFrontLocked(String packageName, int userId) {
        if (!refreshGameTasksLocked(packageName, userId)) return BringGameTaskCode.UNKNOWN;
        TaskRecord target = findReturnableGameTaskLocked(packageName, userId);
        if (target == null) {
            return GameTaskLiveness.noTargetResult(hasPendingGameLaunchLocked(packageName, userId));
        }
        ActivityRecord top = target.getTopActivityRecord();
        if (!verifyOwnedSystemTaskLocked(target, top)
                || !GameTaskLiveness.isReturnableTop(isLiveActivity(top), top.userId, userId,
                        top.info == null ? null : top.info.packageName, packageName)) {
            // State changed since selection. Never infer permission to cold-start from this race.
            return BringGameTaskCode.UNKNOWN;
        }
        try {
            ams.moveTaskToFront(target.id, 0);
            return BringGameTaskCode.MOVED;
        } catch (RuntimeException error) {
            Slog.w(TAG, "moveTaskToFront failed for " + packageName + ": " + error.getMessage());
            if (!refreshGameTasksLocked(packageName, userId)) return BringGameTaskCode.UNKNOWN;
            if (findReturnableGameTaskLocked(packageName, userId) == null) {
                return GameTaskLiveness.noTargetResult(hasPendingGameLaunchLocked(packageName, userId));
            }
            return BringGameTaskCode.FAILED;
        }
    }

    public String getCallingPackage(IBinder token, int userId) {
        synchronized (tasks) {
            synchronizeTasks();
            ActivityRecord activityRecordByToken = findActivityRecordByToken(userId, token);
            if (activityRecordByToken != null) {
                ActivityRecord resultTo = findActivityRecordByToken(userId, activityRecordByToken.resultTo);
                if (resultTo != null) {
                    return resultTo.info.packageName;
                }
                // Privacy: if we can't resolve the "resultTo" link, fall back to the
                // current virtual activity package rather than leaking the host package.
                if (activityRecordByToken.info != null && activityRecordByToken.info.packageName != null) {
                    return activityRecordByToken.info.packageName;
                }
            }
            // Android returns null when there is no calling activity. Returning the
            // host package here only leaks host identity without helping the guest.
            return SandboxEngine.getAppPackageName();
        }
    }

    public ComponentName getCallingActivity(IBinder token, int userId) {
        synchronized (tasks) {
            synchronizeTasks();
            ActivityRecord activityRecordByToken = findActivityRecordByToken(userId, token);
            if (activityRecordByToken != null) {
                ActivityRecord resultTo = findActivityRecordByToken(userId, activityRecordByToken.resultTo);
                if (resultTo != null) {
                    return resultTo.component;
                }
                // Privacy: fall back to the current virtual activity (best-effort).
                if (activityRecordByToken.component != null) {
                    return activityRecordByToken.component;
                }
            }
            String appPkg = SandboxEngine.getAppPackageName();
            if (appPkg != null) {
                return new ComponentName(appPkg, ProxyActivity.P0.class.getName());
            }
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private boolean synchronizeTasks() {
        try {
            List<ActivityManager.RecentTaskInfo> recentTasks = ams.getRecentTasks(100, 0);
            if (recentTasks == null) return false;
            Map<Integer, TaskRecord> newTacks = new LinkedHashMap<>();
            for (int i = recentTasks.size() - 1; i >= 0; i--) {
                ActivityManager.RecentTaskInfo next = recentTasks.get(i);
                TaskRecord taskRecord = tasks.get(next.id);
                if (taskRecord == null)
                    continue;
                newTacks.put(next.id, taskRecord);
            }
            tasks.clear();
            tasks.putAll(newTacks);
            return true;
        } catch (Throwable error) {
            Slog.w(TAG, "Unable to read recent tasks: " + error.getMessage());
            return false;
        }
    }
}
