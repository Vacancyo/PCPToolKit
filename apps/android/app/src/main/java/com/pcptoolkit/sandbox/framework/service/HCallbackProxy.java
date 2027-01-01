package com.pcptoolkit.sandbox.framework.service;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Message;
import android.util.Log;

import androidx.annotation.NonNull;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.pcptoolkit.sandbox.mirror.android.app.ActivityThreadActivityClientRecordContext;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityClient;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityClientActivityClientControllerSingleton;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityManagerNative;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThread;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThreadActivityClientRecord;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThreadCreateServiceData;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThreadH;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManager;
import com.pcptoolkit.sandbox.mirror.android.app.servertransaction.MirrorClientTransaction;
import com.pcptoolkit.sandbox.mirror.android.app.servertransaction.MirrorLaunchActivityItem;
import com.pcptoolkit.sandbox.mirror.android.app.servertransaction.LaunchActivityItemContext;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorHandler;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.IInjectHook;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.proxy.record.ProxyActivityRecord;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;



public class HCallbackProxy implements IInjectHook, Handler.Callback {
    public static final String TAG = "HCallbackStub";
    private Handler.Callback otherCallback;
    private AtomicBoolean being = new AtomicBoolean(false);

    private Handler.Callback getHCallback() {
        return MirrorHandler.get(getH()).mCallback();
    }

    private Handler getH() {
        Object currentActivityThread = SandboxEngine.mainThread();
        return MirrorActivityThread.get(currentActivityThread).mH();
    }

    @Override
    public void injectHook() {
        otherCallback = getHCallback();
        if (otherCallback != null && (otherCallback == this || otherCallback.getClass().getName().equals(this.getClass().getName()))) {
            otherCallback = null;
        }
        MirrorHandler.get(getH())._set_mCallback(this);
    }

    @Override
    public boolean isBadEnv() {
        Handler.Callback hCallback = getHCallback();
        return hCallback != null && hCallback != this;
    }

    @Override
    public boolean handleMessage(@NonNull Message msg) {
        if (!being.getAndSet(true)) {
            try {
                if (BuildCompat.isPie()) {
                    if (msg.what == MirrorActivityThreadH.get().EXECUTE_TRANSACTION()) {
                        if (handleLaunchActivity(msg.obj)) {
                            getH().sendMessageAtFrontOfQueue(Message.obtain(msg));
                            return true;
                        }
                    }
                } else {
                    if (msg.what == MirrorActivityThreadH.get().LAUNCH_ACTIVITY()) {
                        if (handleLaunchActivity(msg.obj)) {
                            getH().sendMessageAtFrontOfQueue(Message.obtain(msg));
                            return true;
                        }
                    }
                }
                if (msg.what == MirrorActivityThreadH.get().CREATE_SERVICE()) {
                    return handleCreateService(msg.obj);
                }
                if (otherCallback != null) {
                    return otherCallback.handleMessage(msg);
                }
                return false;
            } finally {
                being.set(false);
            }
        }
        return false;
    }

    private Object getLaunchActivityItem(Object clientTransaction) {
        List<Object> mActivityCallbacks = MirrorClientTransaction.get(clientTransaction).mActivityCallbacks();

        if (mActivityCallbacks == null) {
            Slog.e(TAG, "mActivityCallbacks is null for clientTransaction: " + clientTransaction);
            return null;
        }

        for (Object obj : mActivityCallbacks) {
            if (MirrorLaunchActivityItem.getRealClass().getName().equals(obj.getClass().getCanonicalName())) {
                return obj;
            }
        }
        return null;
    }

    private boolean handleLaunchActivity(Object client) {
        Object r;
        if (BuildCompat.isPie()) {
            
            r = getLaunchActivityItem(client);
        } else {
            
            r = client;
        }
        if (r == null)
            return false;

        Intent intent;
        IBinder token;
        if (BuildCompat.isPie()) {
            intent = MirrorLaunchActivityItem.get(r).mIntent();
            token = MirrorClientTransaction.get(client).mActivityToken();
        } else {
            ActivityThreadActivityClientRecordContext clientRecordContext = MirrorActivityThreadActivityClientRecord.get(r);
            intent = clientRecordContext.intent();
            token = clientRecordContext.token();
        }

        if (intent == null)
            return false;

        ProxyActivityRecord stubRecord = ProxyActivityRecord.create(intent);
        ActivityInfo activityInfo = stubRecord.activityInfo;
        if (activityInfo != null) {
            if (SandboxActivityThread.getAppConfig() == null) {
                SandboxEngine.getSandboxActivityManager().restartProcess(activityInfo.packageName, activityInfo.processName, stubRecord.userId);

                if (SandboxActivityThread.getAppConfig() == null) {
                    throw new IllegalStateException("Proxy process restart did not initialize the guest");
                }
                Intent launchIntentForPackage = SandboxEngine.getSandboxPackageManager().getLaunchIntentForPackage(activityInfo.packageName, stubRecord.userId);
                if (launchIntentForPackage == null) {
                    throw new IllegalStateException("Proxy restart has no valid launch activity");
                }
                intent.setExtrasClassLoader(this.getClass().getClassLoader());
                ProxyActivityRecord.saveStub(intent, launchIntentForPackage, stubRecord.activityInfo, stubRecord.activityRecord, stubRecord.userId);
                if (BuildCompat.isPie()) {
                    LaunchActivityItemContext launchActivityItemContext = MirrorLaunchActivityItem.get(r);
                    launchActivityItemContext._set_mIntent(intent);
                    launchActivityItemContext._set_mInfo(activityInfo);
                } else {
                    ActivityThreadActivityClientRecordContext clientRecordContext = MirrorActivityThreadActivityClientRecord.get(r);
                    clientRecordContext._set_intent(intent);
                    clientRecordContext._set_activityInfo(activityInfo);
                }
                return true;
            }
            
            if (!SandboxActivityThread.currentActivityThread().isInit()) {
                SandboxActivityThread.currentActivityThread().bindApplication(activityInfo.packageName,
                        activityInfo.processName);
                if (!SandboxActivityThread.currentActivityThread().isInit()) {
                    throw new IllegalStateException("Guest application did not finish binding");
                }
                return true;
            }

            int taskId = MirrorIActivityManager.get(MirrorActivityManagerNative.get().getDefault()).getTaskForActivity(token, false);
            SandboxEngine.getSandboxActivityManager().onActivityCreated(taskId, token, stubRecord.activityRecord);

            ClassLoader guestClassLoader = SandboxActivityThread.getApplication().getClassLoader();
            stubRecord.restoreTargetExtras(guestClassLoader);
            if(BuildCompat.isTiramisu()){
                LaunchActivityItemContext launchActivityItemContext = MirrorLaunchActivityItem.get(r);
                launchActivityItemContext._set_mIntent(stubRecord.target);
                launchActivityItemContext._set_mInfo(activityInfo);
            } else if (BuildCompat.isS()) {
                Object record = MirrorActivityThread.get(SandboxEngine.mainThread()).getLaunchingActivity(token);
                ActivityThreadActivityClientRecordContext clientRecordContext = MirrorActivityThreadActivityClientRecord.get(record);
                clientRecordContext._set_intent(stubRecord.target);
                clientRecordContext._set_activityInfo(activityInfo);
                clientRecordContext._set_packageInfo(SandboxActivityThread.currentActivityThread().getPackageInfo());

                checkActivityClient();
            } else if (BuildCompat.isPie()) {
                LaunchActivityItemContext launchActivityItemContext = MirrorLaunchActivityItem.get(r);
                launchActivityItemContext._set_mIntent(stubRecord.target);
                launchActivityItemContext._set_mInfo(activityInfo);
            } else {
                ActivityThreadActivityClientRecordContext clientRecordContext = MirrorActivityThreadActivityClientRecord.get(r);
                clientRecordContext._set_intent(stubRecord.target);
                clientRecordContext._set_activityInfo(activityInfo);
            }
        }
        return false;
    }

    private boolean handleCreateService(Object data) {
        if (SandboxActivityThread.getAppConfig() != null) {
            String appPackageName = SandboxActivityThread.getAppPackageName();
            assert appPackageName != null;

            ServiceInfo serviceInfo = MirrorActivityThreadCreateServiceData.get(data).info();
            if (!serviceInfo.name.equals(ProxyManifest.getProxyService(SandboxActivityThread.getAppPid()))
                    && !serviceInfo.name.equals(ProxyManifest.getProxyJobService(SandboxActivityThread.getAppPid()))) {
                Slog.d(TAG, "handleCreateService: " + data);
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(appPackageName, serviceInfo.name));
                SandboxEngine.getSandboxActivityManager().startService(intent, null, false, SandboxActivityThread.getUserId());
                return true;
            }
        }
        return false;
    }

    private void checkActivityClient() {
        try {
            Object activityClientController = MirrorActivityClient.get().getActivityClientController();
            if (!(activityClientController instanceof Proxy)) {
                IActivityClientProxy iActivityClientProxy = new IActivityClientProxy(activityClientController);
                iActivityClientProxy.onlyProxy(true);
                iActivityClientProxy.injectHook();
                Object instance = MirrorActivityClient.get().getInstance();
                Object o = MirrorActivityClient.get(instance).INTERFACE_SINGLETON();
                MirrorActivityClientActivityClientControllerSingleton.get(o)._set_mKnownInstance(iActivityClientProxy.getProxyInvocation());
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
