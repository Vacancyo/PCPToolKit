package com.pcptoolkit.sandbox.framework.service;

import android.Manifest;
import android.app.ActivityManager;
import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Context;
import android.content.IIntentReceiver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.os.IBinder;
import android.os.IInterface;
import android.text.TextUtils;
import android.util.Log;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Objects;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityManagerNative;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityManagerOreo;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManagerContentProviderHolder;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorLoadedApkReceiverDispatcher;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorLoadedApkReceiverDispatcherInnerReceiver;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorLoadedApkServiceDispatcher;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorLoadedApkServiceDispatcherInnerConnection;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorContentProviderHolderOreo;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorContentProviderNative;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorUserInfo;
import com.pcptoolkit.sandbox.mirror.android.util.MirrorSingleton;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.core.env.AppSystemEnv;
import com.pcptoolkit.sandbox.compat.pvz2.Pvz2GameServiceCompat;
import com.pcptoolkit.sandbox.core.env.SamsungHealthCompat;
import com.pcptoolkit.sandbox.entity.AppConfig;
import com.pcptoolkit.sandbox.entity.am.RunningAppProcessInfo;
import com.pcptoolkit.sandbox.entity.am.RunningServiceInfo;
import com.pcptoolkit.sandbox.framework.delegate.ContentProviderDelegate;
import com.pcptoolkit.sandbox.framework.delegate.InnerReceiverDelegate;
import com.pcptoolkit.sandbox.framework.delegate.ServiceConnectionDelegate;
import com.pcptoolkit.sandbox.framework.client.SandboxActivityManager;
import com.pcptoolkit.sandbox.framework.client.SandboxPackageManager;
import com.pcptoolkit.sandbox.framework.hook.ClassInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.framework.hook.ScanClass;
import com.pcptoolkit.sandbox.framework.hook.PkgMethodProxy;
import com.pcptoolkit.sandbox.framework.service.context.ContentProviderStub;
import com.pcptoolkit.sandbox.framework.service.context.VirtualMediaProviderStub;
import com.pcptoolkit.sandbox.media.SandboxMediaContract;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.proxy.record.ProxyBroadcastRecord;
import com.pcptoolkit.sandbox.proxy.record.ProxyPendingRecord;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;
import com.pcptoolkit.sandbox.reflection.utils.Reflector;
import com.pcptoolkit.sandbox.compat.android.ActivityManagerCompat;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;
import com.pcptoolkit.sandbox.compat.android.ParceledListSliceCompat;
import com.pcptoolkit.sandbox.compat.android.TaskDescriptionCompat;
import com.pcptoolkit.sandbox.utils.Slog;

import static android.content.Context.RECEIVER_EXPORTED;
import static android.content.Context.RECEIVER_NOT_EXPORTED;
import static android.content.pm.PackageManager.GET_META_DATA;
import static android.content.pm.PackageManager.PERMISSION_GRANTED;


@ScanClass(ActivityManagerCommonProxy.class)
public class IActivityManagerProxy extends ClassInvocationStub {
    public static final String TAG = "ActivityManagerStub";

    private static final String PKG_SAMSUNG_HEALTH = "com.sec.android.app.shealth";
    private static final String PKG_SAMSUNG_ACCOUNT = "com.osp.app.signin";
    private static final String AUTH_SAMSUNG_ACCOUNT_MANAGER_PROVIDER = "com.samsung.android.samsungaccount.accountmanagerprovider";

    @Override
    protected Object getWho() {
        Object iActivityManager = null;
        if (BuildCompat.isOreo()) {
            iActivityManager = MirrorActivityManagerOreo.get().IActivityManagerSingleton();
        } else if (BuildCompat.isL()) {
            iActivityManager = MirrorActivityManagerNative.get().gDefault();
        }
        return MirrorSingleton.get(iActivityManager).get();
    }

    @Override
    protected void inject(Object base, Object proxy) {
        Object iActivityManager = null;
        if (BuildCompat.isOreo()) {
            iActivityManager = MirrorActivityManagerOreo.get().IActivityManagerSingleton();
        } else if (BuildCompat.isL()) {
            iActivityManager = MirrorActivityManagerNative.get().gDefault();
        }
        MirrorSingleton.get(iActivityManager)._set_mInstance(proxy);
    }

    @Override
    public boolean isBadEnv() {
        return getProxyInvocation() != getWho();
    }

    @Override
    protected void onBindMethod() {
        super.onBindMethod();
        addMethodHook(new PkgMethodProxy("getAppStartMode"));
        addMethodHook(new PkgMethodProxy("setAppLockedVerifying"));
        addMethodHook(new PkgMethodProxy("reportJunkFromApp"));
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException e) {
            
            String methodName = method.getName();
            Slog.w(TAG, "ActivityManager invoke: SecurityException in " + methodName + ", returning safe default", e);
            
            
            if (methodName.startsWith("set") || methodName.startsWith("update")) {
                return null; 
            } else if (methodName.startsWith("get") || methodName.startsWith("query")) {
                return null; 
            } else if (methodName.startsWith("start") || methodName.startsWith("bind")) {
                return false; 
            } else if (methodName.startsWith("stop") || methodName.startsWith("unbind")) {
                return true; 
            } else {
                return null; 
            }
        } catch (Exception e) {
            Slog.e(TAG, "ActivityManager invoke: Unexpected error in " + method.getName(), e);
            return super.invoke(proxy, method, args);
        }
    }

    @ProxyMethod("getContentProvider")
    public static class GetContentProvider extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int authIndex = getAuthIndex();
            Object auth = args[authIndex];
            Object content = null;

            if (auth instanceof String) {
                if (ProxyManifest.isProxy((String) auth)) {
                    return method.invoke(who, args);
                }

                if (BuildCompat.isQ()) {
                    args[1] = SandboxEngine.getHostPkg();
                }

                if ("media".equals(auth)) {
                    args[authIndex] = ProxyManifest.getMediaProviderAuthority();
                    content = method.invoke(who, args);
                    if (content != null) {
                        ProviderInfo providerInfo = SandboxEngine.getPackageManager()
                                .resolveContentProvider(ProxyManifest.getMediaProviderAuthority(), GET_META_DATA);
                        if (providerInfo != null) {
                            providerInfo = new ProviderInfo(providerInfo);
                            providerInfo.authority = SandboxMediaContract.PUBLIC_AUTHORITY;
                            Reflector.with(content).field("info").set(providerInfo);
                        }

                        IInterface provider = BuildCompat.isOreo()
                                ? MirrorContentProviderHolderOreo.get(content).provider()
                                : MirrorIActivityManagerContentProviderHolder.get(content).provider();
                        if (provider != null) {
                            IInterface wrapped = new VirtualMediaProviderStub().wrapper(provider, SandboxEngine.getHostPkg());
                            if (BuildCompat.isOreo()) {
                                MirrorContentProviderHolderOreo.get(content)._set_provider(wrapped);
                            } else {
                                MirrorIActivityManagerContentProviderHolder.get(content)._set_provider(wrapped);
                            }
                        }
                    }
                    return content;
                }

                ProviderInfo openHostProviderInfo = SandboxEngine.getPackageManager()
                        .resolveContentProvider((String) auth, GET_META_DATA);
                if (openHostProviderInfo != null
                        && AppSystemEnv.isOpenPackage(openHostProviderInfo.packageName)) {
                    // Default Samsung Health behavior should not use the phone's Samsung Account
                    // app/provider. Allow it only when the per-app fallback toggle is enabled.
                    try {
                        String callerPackage = SandboxActivityThread.getAppPackageName();
                        if (PKG_SAMSUNG_HEALTH.equals(callerPackage)
                                && AUTH_SAMSUNG_ACCOUNT_MANAGER_PROVIDER.equals(auth)
                                && PKG_SAMSUNG_ACCOUNT.equals(openHostProviderInfo.packageName)
                                && !SamsungHealthCompat.isHostSamsungAccountFallbackEnabled(SandboxActivityThread.getUserId(), callerPackage)) {
                            Slog.w(TAG, "Blocked open host provider for Samsung Health (fallback disabled): "
                                    + auth + " -> " + openHostProviderInfo.packageName);
                            return null;
                        }
                    } catch (Throwable ignored) {
                    }

                    content = method.invoke(who, args);
                    if (content != null) {
                        ContentProviderDelegate.update(content, (String) auth);
                    }
                    Slog.d(TAG, "Passing through open host provider: " + auth
                            + " -> " + openHostProviderInfo.packageName);
                    return content;
                }

                if (auth.equals("settings")
                        || auth.equals("media")
                        || auth.equals("telephony")
                        || ((String) auth).contains("com.google.android.gms")
                        || ((String) auth).contains("com.android.vending")
                        || ((String) auth).contains("com.google.android.gsf")
                        || auth.equals("com.google.android.gms.chimera")
                        || auth.equals("com.huawei.android.launcher.settings")
                        || auth.equals("com.hihonor.android.launcher.settings")) {
                    content = method.invoke(who, args);
                    ContentProviderDelegate.update(content, (String) auth);
                    return content;
                } else {
                    

                    ProviderInfo providerInfo = SandboxEngine.getSandboxPackageManager()
                            .resolveContentProvider(
                                    (String) auth, GET_META_DATA, SandboxActivityThread.getUserId());
                    if (providerInfo == null) {
                        
                        return null;
                    }

                    
                    IBinder providerBinder = null;
                    if (SandboxActivityThread.getAppPid() != -1) {
                        AppConfig appConfig = SandboxEngine.getSandboxActivityManager()
                                .initProcess(
                                        providerInfo.packageName,
                                        providerInfo.processName,
                                        SandboxActivityThread.getUserId());
                        if (appConfig.bpid != SandboxActivityThread.getAppPid()) {
                            providerBinder = SandboxEngine.getSandboxActivityManager()
                                    .acquireContentProviderClient(providerInfo);
                        }
                        args[authIndex] = ProxyManifest.getProxyAuthorities(appConfig.bpid);
                        args[getUserIndex()] = SandboxEngine.getHostUserId();
                    }
                    if (providerBinder == null)
                        return null;

                    content = method.invoke(who, args);
                    Reflector.with(content).field("info").set(providerInfo);
                    Reflector.with(content)
                            .field("provider")
                            .set(
                                    new ContentProviderStub()
                                            .wrapper(
                                                    MirrorContentProviderNative.get().asInterface(providerBinder),
                                                    providerInfo.packageName));
                }

                return content;
            }
            return method.invoke(who, args);
        }

        protected int getAuthIndex() {
            
            if (BuildCompat.isQ()) {
                return 2;
            } else {
                return 1;
            }
        }

        protected int getUserIndex() {
            return getAuthIndex() + 1;
        }
    }

    @ProxyMethod("isBackgroundRestricted")
    public static class IsBackgroundRestricted extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                if (args != null) {
                    for (int i = 0; i < args.length; i++) {
                        if (args[i] instanceof String) {
                            String pkg = (String) args[i];
                            String hostPkg = SandboxEngine.getHostPkg();
                            String vPkg = SandboxActivityThread.getAppPackageName();
                            if (!TextUtils.isEmpty(pkg)
                                    && !TextUtils.isEmpty(hostPkg)
                                    && Objects.equals(pkg, vPkg)
                                    && !Objects.equals(pkg, hostPkg)) {
                                args[i] = hostPkg;
                            }
                            break;
                        }
                    }
                }
                return method.invoke(who, args);
            } catch (Throwable e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                if (cause instanceof IllegalArgumentException) {
                    String msg = cause.getMessage();
                    if (msg != null && msg.contains("cannot query restriction state")) {
                        Slog.w(TAG, "UID/package mismatch in isBackgroundRestricted, returning false: " + msg);
                        return false;
                    }
                }
                throw e;
            }
        }
    }

    @ProxyMethod("startService")
    public static class StartService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Intent intent = (Intent) args[1];
            String resolvedType = (String) args[2];
            String targetPackage = intent.getComponent() != null
                    ? intent.getComponent().getPackageName() : intent.getPackage();
            if (Pvz2GameServiceCompat.isHostXiaomiGameService(targetPackage)) {
                MethodParameterUtils.replaceFirstAppPkg(args);
                return method.invoke(who, args);
            }
            ResolveInfo resolveInfo = SandboxEngine.getSandboxPackageManager().resolveService(intent, 0, resolvedType, SandboxActivityThread.getUserId());
            if (resolveInfo == null) {
                return method.invoke(who, args);
            }

            int requireForegroundIndex = getRequireForeground();
            boolean requireForeground = false;
            if (requireForegroundIndex != -1) {
                requireForeground = (boolean) args[requireForegroundIndex];
            }
            return SandboxEngine.getSandboxActivityManager().startService(intent, resolvedType, requireForeground, SandboxActivityThread.getUserId());
        }

        public int getRequireForeground() {
            if (BuildCompat.isOreo()) {
                return 3;
            }
            return -1;
        }
    }

    @ProxyMethod("stopService")
    public static class StopService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                Intent intent = (Intent) args[1];
                String resolvedType = (String) args[2];
                
                                        
                        if (intent != null && intent.getComponent() != null) {
                            String servicePackage = intent.getComponent().getPackageName();
                            String currentPackage = SandboxActivityThread.getAppPackageName();

                            
                            if (!servicePackage.equals(currentPackage)) {
                                Slog.w(TAG, "StopService: Attempting to stop service from different package: " +
                                        servicePackage + " (current: " + currentPackage + "), returning false");
                                return false;
                            }
                        }
                
                return SandboxEngine.getSandboxActivityManager().stopService(intent, resolvedType, SandboxActivityThread.getUserId());
            } catch (SecurityException e) {
                Slog.w(TAG, "StopService: SecurityException caught, returning false", e);
                return false;
            } catch (Exception e) {
                Slog.e(TAG, "StopService: Error stopping service", e);
                return false;
            }
        }
    }

    @ProxyMethod("stopServiceToken")
    public static class StopServiceToken extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                ComponentName componentName = (ComponentName) args[0];
                IBinder token = (IBinder) args[1];
                
                                        
                        if (componentName != null) {
                            String servicePackage = componentName.getPackageName();
                            String currentPackage = SandboxActivityThread.getAppPackageName();

                            
                            if (!servicePackage.equals(currentPackage)) {
                                Slog.w(TAG, "StopServiceToken: Attempting to stop service from different package: " +
                                        servicePackage + " (current: " + currentPackage + "), returning true");
                                return true;
                            }
                        }
                
                SandboxEngine.getSandboxActivityManager().stopServiceToken(componentName, token, SandboxActivityThread.getUserId());
                return true;
            } catch (SecurityException e) {
                Slog.w(TAG, "StopServiceToken: SecurityException caught, returning true", e);
                return true;
            } catch (Exception e) {
                Slog.e(TAG, "StopServiceToken: Error stopping service token", e);
                return true;
            }
        }
    }

    @ProxyMethod("setActivityLocusContext")
    public static class SetActivityLocusContext extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                                        
                        if (args != null && args.length >= 2) {
                            String targetPackage = (String) args[1];
                            String currentPackage = SandboxActivityThread.getAppPackageName();

                            
                            if (targetPackage != null && !targetPackage.equals(currentPackage)) {
                                Slog.w(TAG, "SetActivityLocusContext: Attempting to set locus context for different package: " +
                                        targetPackage + " (current: " + currentPackage + "), returning success");
                                return null; 
                            }
                        }
                
                
                return method.invoke(who, args);
            } catch (SecurityException e) {
                Slog.w(TAG, "SetActivityLocusContext: SecurityException caught, returning success", e);
                return null; 
            } catch (Exception e) {
                Slog.e(TAG, "SetActivityLocusContext: Error setting locus context", e);
                return null; 
            }
        }
    }

    public static Object BindServiceCommon(Object who, Method method, Object[] args,int callingPackageIndex) throws Throwable {
        try {
            Intent intent = (Intent) args[2];
            String resolvedType = (String) args[3];
            IServiceConnection connection = (IServiceConnection) args[4];

            
            if (intent == null) {
                Slog.w(TAG, "BindServiceCommon: Intent is null, proceeding with original call");
                return method.invoke(who, args);
            }

            

            int userId = intent.getIntExtra("_B_|_UserId", -1);
            userId = userId == -1 ? SandboxActivityThread.getUserId() : userId;
            ResolveInfo resolveInfo = SandboxEngine.getSandboxPackageManager().resolveService(intent, 0, resolvedType, userId);
            ComponentName component = intent.getComponent();
            String targetPackage = component != null ? component.getPackageName() : intent.getPackage();
            if (Pvz2GameServiceCompat.isHostXiaomiGameService(targetPackage)) {
                Object previousCallingPackage = callingPackageIndex < args.length
                        ? args[callingPackageIndex] : null;
                args[callingPackageIndex] = SandboxEngine.getHostPkg();
                Log.i("PcpGameService", "bindService 宿主路由: target=" + targetPackage
                        + ", component=" + component
                        + ", callingPackage " + previousCallingPackage + " -> "
                        + SandboxEngine.getHostPkg());
                try {
                    Object result = method.invoke(who, args);
                    Log.i("PcpGameService", "bindService 宿主路由返回: " + result);
                    return result;
                } catch (Throwable error) {
                    Log.e("PcpGameService", "bindService 宿主路由失败", error);
                    throw error;
                }
            }
            if (resolveInfo != null || AppSystemEnv.isOpenPackage(component)) {
                Intent proxyIntent = SandboxEngine.getSandboxActivityManager().bindService(intent,
                        connection == null ? null : connection.asBinder(),
                        resolvedType,
                        userId);
                if (connection != null) {
                    if (intent.getComponent() == null && resolveInfo != null) {
                        intent.setComponent(new ComponentName(resolveInfo.serviceInfo.packageName, resolveInfo.serviceInfo.name));
                    }
                    IServiceConnection proxy = ServiceConnectionDelegate.createProxy(connection, intent);
                    args[4] = proxy;

                    WeakReference<?> weakReference = MirrorLoadedApkServiceDispatcherInnerConnection.get(connection).mDispatcher();
                    if (weakReference != null) {
                        MirrorLoadedApkServiceDispatcher.get(weakReference.get())._set_mConnection(proxy);
                    }
                }

                
                if (proxyIntent != null && proxyIntent.getComponent() != null && 
                    proxyIntent.getComponent().getPackageName().equals(SandboxEngine.getHostPkg())){
                    int flagsIndex = getFlagsIndex(args);
                    if (flagsIndex >= 0) {
                        int flags = MethodParameterUtils.toInt(args[flagsIndex]);
                        flags &= ~Context.BIND_EXTERNAL_SERVICE;
                        args[flagsIndex] = flags;
                    }
                }
                args[callingPackageIndex] = SandboxEngine.getHostPkg();

                if (proxyIntent != null) {
                    args[2] = proxyIntent;
                    return method.invoke(who, args);
                }
            }
            return method.invoke(who, args);
        } catch (Exception e) {
            Slog.e(TAG, "BindServiceCommon: Unexpected error", e);
            return method.invoke(who, args);
        }
    }

    private static int getFlagsIndex(Object[] args) {
        
        for (int i = 5; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof Integer || arg instanceof Long) {
                return i;
            }
        }
        return -1;
    }
    @ProxyMethod("bindService")
    public static class BindService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return BindServiceCommon(who,method,args,6);
        }

        @Override
        protected boolean isEnable() {
            return SandboxEngine.get().isSandboxAppProcess() || SandboxEngine.get().isServerProcess();
        }
    }

    
    @ProxyMethod("bindServiceInstance")
    public static class bindServiceInstance extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args != null && args.length > 6) {
                // Android 14+/16 rejects instance names for normal non-isolated
                // proxy services. Our proxy layer already multiplexes by extras,
                // so keep the sandbox bind path and strip the framework-level
                // instance token before the real bind.
                args[6] = null;
            }
            return BindServiceCommon(who,method,args,7);
        }

        @Override
        protected boolean isEnable() {
            return SandboxEngine.get().isSandboxAppProcess() || SandboxEngine.get().isServerProcess();
        }
    }

    
    @ProxyMethod("bindIsolatedService")
    public static class BindIsolatedService extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            args[6] = null;
            return BindServiceCommon(who,method,args,7);
        }

        @Override
        protected boolean isEnable() {
            return SandboxEngine.get().isSandboxAppProcess() || SandboxEngine.get().isServerProcess();
        }
    }

    @ProxyMethod("unbindService")
    public static class UnbindService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IServiceConnection iServiceConnection = (IServiceConnection) args[0];
            if (iServiceConnection == null) {
                return method.invoke(who, args);
            }
            SandboxEngine.getSandboxActivityManager().unbindService(iServiceConnection.asBinder(), SandboxActivityThread.getUserId());
            ServiceConnectionDelegate delegate = ServiceConnectionDelegate.getDelegate(iServiceConnection.asBinder());
            if (delegate != null) {
                args[0] = delegate;
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getRunningAppProcesses")
    public static class GetRunningAppProcesses extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            RunningAppProcessInfo runningAppProcesses = SandboxActivityManager.get().getRunningAppProcesses(SandboxActivityThread.getAppPackageName(), SandboxActivityThread.getUserId());
            if (runningAppProcesses == null) {
                return new ArrayList<>();
            }
            return runningAppProcesses.mAppProcessInfoList;
        }
    }

    @ProxyMethod("getServices")
    public static class GetServices extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            RunningServiceInfo runningServices = SandboxActivityManager.get().getRunningServices(SandboxActivityThread.getAppPackageName(), SandboxActivityThread.getUserId());
            if (runningServices == null) {
                return new ArrayList<>();
            }
            return runningServices.mRunningServiceInfoList;
        }
    }

    @ProxyMethod("getIntentSender")
    public static class GetIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int type = (int) args[0];
            Intent[] intents = (Intent[]) args[getIntentsIndex(args)];
            MethodParameterUtils.replaceFirstAppPkg(args);

            int hostUserId = SandboxEngine.getHostUserId();
            if (hostUserId != 0 && args.length > 0 && args[args.length - 1] instanceof Integer) {
                int userId = (int) args[args.length - 1];
                if (userId == 0 || userId == -1) {
                    args[args.length - 1] = hostUserId;
                }
            }

            for (int i = 0; i < intents.length; i++) {
                Intent intent = intents[i];
                switch (type) {
                    case ActivityManagerCompat.INTENT_SENDER_ACTIVITY:
                        Intent shadow = new Intent();
                        shadow.setComponent(new ComponentName(SandboxEngine.getHostPkg(), ProxyManifest.getProxyPendingActivity(SandboxActivityThread.getAppPid())));
                        ProxyPendingRecord.saveStub(shadow, intent, SandboxActivityThread.getUserId());
                        intents[i] = shadow;
                        break;
                }
            }
            IInterface invoke = (IInterface) method.invoke(who, args);
            if (invoke != null) {
                String[] packagesForUid = SandboxPackageManager.get().getPackagesForUid(SandboxActivityThread.getCallingBUid());
                if (packagesForUid.length < 1) {
                    packagesForUid = new String[]{SandboxEngine.getHostPkg()};
                }
                SandboxEngine.getSandboxActivityManager().getIntentSender(invoke.asBinder(), packagesForUid[0], SandboxActivityThread.getCallingBUid());
            }
            return invoke;
        }

        private int getIntentsIndex(Object[] args) {
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Intent[]) {
                    return i;
                }
            }
            if (BuildCompat.isR()) {
                return 6;
            } else {
                return 5;
            }
        }
    }

    @ProxyMethod("getPackageForIntentSender")
    public static class getPackageForIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IInterface invoke = (IInterface) args[0];
            return SandboxEngine.getSandboxActivityManager().getPackageForIntentSender(invoke.asBinder());
        }
    }

    @ProxyMethod("getUidForIntentSender")
    public static class getUidForIntentSender extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            IInterface invoke = (IInterface) args[0];
            return SandboxEngine.getSandboxActivityManager().getUidForIntentSender(invoke.asBinder());
        }
    }

    @ProxyMethod("getIntentSenderWithSourceToken")
    public static class GetIntentSenderWithSourceToken extends GetIntentSender {
    }

    @ProxyMethod("getIntentSenderWithFeature")
    public static class GetIntentSenderWithFeature extends GetIntentSender {
    }

    @ProxyMethod("broadcastIntentWithFeature")
    public static class BroadcastIntentWithFeature extends BroadcastIntent {
    }

    @ProxyMethod("broadcastIntent")
    public static class BroadcastIntent extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int hostUserId = SandboxEngine.getHostUserId();
            if (hostUserId != 0 && args != null && args.length > 0) {
                int lastIndex = args.length - 1;
                if (args[lastIndex] instanceof Integer) {
                    int userId = (int) args[lastIndex];
                    if (userId == 0) {
                        args[lastIndex] = hostUserId;
                    }
                }
            }

            int intentIndex = getIntentIndex(args);
            Intent intent = (Intent) args[intentIndex];
            String resolvedType = (String) args[intentIndex + 1];
            Intent proxyIntent = SandboxEngine.getSandboxActivityManager().sendBroadcast(intent, resolvedType, SandboxActivityThread.getUserId());
            if (proxyIntent != null) {
                proxyIntent.setExtrasClassLoader(SandboxActivityThread.getApplication().getClassLoader());
                ProxyBroadcastRecord.saveStub(proxyIntent, intent, SandboxActivityThread.getUserId());
                args[intentIndex] = proxyIntent;
            }
            
            for (int i = 0; i < args.length; i++) {
                Object o = args[i];
                if (o instanceof String[]) {
                    args[i] = null;
                }
            }
            return method.invoke(who, args);
        }

        int getIntentIndex(Object[] args) {
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof Intent) {
                    return i;
                }
            }
            return 1;
        }
    }

    @ProxyMethod("unregisterReceiver")
    public static class unregisterReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("finishReceiver")
    public static class finishReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("publishService")
    public static class PublishService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("peekService")
    public static class PeekService extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceLastAppPkg(args);
            Intent intent = (Intent) args[0];
            String resolvedType = (String) args[1];
            IBinder peek = SandboxEngine.getSandboxActivityManager().peekService(intent, resolvedType, SandboxActivityThread.getUserId());
            return peek;
        }
    }

    
    @ProxyMethod("sendIntentSender")
    public static class SendIntentSender extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    
    @ProxyMethod("registerReceiverWithFeature")
    public static class RegisterReceiverWithFeature extends MethodHook{
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);

            int hostUserId = SandboxEngine.getHostUserId();
            int userIdIndex = getUserIdIndex();
            if (hostUserId != 0 && userIdIndex >= 0 && userIdIndex < args.length && args[userIdIndex] instanceof Integer) {
                int userId = (int) args[userIdIndex];
                if (userId == 0 || userId == -1) {
                    args[userIdIndex] = hostUserId;
                }
            }

            int receiverIndex = getReceiverIndex();
            if (args[receiverIndex] != null) {
                IIntentReceiver intentReceiver = (IIntentReceiver) args[receiverIndex];
                IIntentReceiver proxy = InnerReceiverDelegate.createProxy(intentReceiver);

                WeakReference<?> weakReference = MirrorLoadedApkReceiverDispatcherInnerReceiver.get(intentReceiver).mDispatcher();
                if (weakReference != null) {
                    MirrorLoadedApkReceiverDispatcher.get(weakReference.get())._set_mIIntentReceiver(proxy);
                }

                args[receiverIndex] = proxy;
            }
            
            if (args[getPermissionIndex()] != null) {
                args[getPermissionIndex()] = null;
            }

            if (BuildCompat.isU()) {
                int flagsIndex = args.length - 1;
                int flags = (int)args[flagsIndex];
                if((flags & RECEIVER_NOT_EXPORTED) == 0 && (flags & RECEIVER_EXPORTED) == 0){
                    flags |= RECEIVER_NOT_EXPORTED;
                }
                args[flagsIndex] = flags;
            }

            return method.invoke(who, args);
        }

        public int getReceiverIndex() {
            if (BuildCompat.isS()) {
                return 4;
            }
            return 3;
        }

        public int getPermissionIndex() {
            if (BuildCompat.isS()) {
                return 6;
            }
            return 5;
        }

        public int getUserIdIndex() {
            return getPermissionIndex() + 1;
        }
    }

    
    @ProxyMethod("registerReceiver")
    public static class RegisterReceiver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            int receiverIndex = 2;
            if (args[receiverIndex] != null) {
                IIntentReceiver intentReceiver = (IIntentReceiver) args[receiverIndex];
                IIntentReceiver proxy = InnerReceiverDelegate.createProxy(intentReceiver);

                WeakReference<?> weakReference = MirrorLoadedApkReceiverDispatcherInnerReceiver.get(intentReceiver).mDispatcher();
                if (weakReference != null) {
                    MirrorLoadedApkReceiverDispatcher.get(weakReference.get())._set_mIIntentReceiver(proxy);
                }

                args[receiverIndex] = proxy;
            }
            int permissionIndex = 4;
            
            if (args[permissionIndex] != null) {
                args[permissionIndex] = null;
            }

            int hostUserId = SandboxEngine.getHostUserId();
            int userIdIndex = permissionIndex + 1;
            if (hostUserId != 0 && userIdIndex < args.length && args[userIdIndex] instanceof Integer) {
                int userId = (int) args[userIdIndex];
                if (userId == 0 || userId == -1) {
                    args[userIdIndex] = hostUserId;
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("grantUriPermission")
    public static class GrantUriPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceLastUid(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("setServiceForeground")
    public static class setServiceForeground extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            
            
            for (int i = args.length - 1; i >= 0; i--) {
                if (args[i] instanceof Integer) {
                    args[i] = 0; 
                    break;
                }
            }
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("updateServiceGroup")
    public static class UpdateServiceGroup extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) {
            // Virtual service bindings are tracked by the sandbox, not the host AMS.
            // Forwarding host-side group updates can fail with
            // "Could not find connection for BinderProxy" on Android 16.
            return null;
        }
    }

    @ProxyMethod("getHistoricalProcessExitReasons")
    public static class getHistoricalProcessExitReasons extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
    }

    @ProxyMethod("getCurrentUser")
    public static class getCurrentUser extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object sandboxUser = MirrorUserInfo.get()._new(SandboxActivityThread.getUserId(), "PCP Sandbox", MirrorUserInfo.get().FLAG_PRIMARY());
            return sandboxUser;
        }
    }

    @ProxyMethod("checkPermission")
    public static class checkPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceLastUid(args);
            String permission = (String) args[0];
            if (permission.equals(Manifest.permission.ACCOUNT_MANAGER)
                    || permission.equals(Manifest.permission.SEND_SMS)
                    || permission.equals(Manifest.permission.INTERNET)) {
                return PackageManager.PERMISSION_GRANTED;
            }
            
            
            if (isAudioPermission(permission)) {
                Slog.d(TAG, "ActivityManager checkPermission: Granting audio permission: " + permission);
                return PackageManager.PERMISSION_GRANTED;
            }

            
            if (isStorageOrMediaPermission(permission)) {
                Slog.d(TAG, "ActivityManager checkPermission: Granting storage/media permission: " + permission);
                return PackageManager.PERMISSION_GRANTED;
            }
            
            return method.invoke(who, args);
        }
    }

    
    private static boolean isAudioPermission(String permission) {
        if (permission == null) return false;
        return permission.equals(Manifest.permission.RECORD_AUDIO)
                || permission.equals(Manifest.permission.CAPTURE_AUDIO_OUTPUT)
                || permission.equals(Manifest.permission.MODIFY_AUDIO_SETTINGS)
                || permission.equals("android.permission.FOREGROUND_SERVICE_MICROPHONE")
                || permission.equals("android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION")
                || permission.equals("android.permission.FOREGROUND_SERVICE_CAMERA")
                || permission.equals("android.permission.FOREGROUND_SERVICE_LOCATION")
                || permission.equals("android.permission.FOREGROUND_SERVICE_HEALTH")
                || permission.equals("android.permission.FOREGROUND_SERVICE_DATA_SYNC")
                || permission.equals("android.permission.FOREGROUND_SERVICE_SPECIAL_USE")
                || permission.equals("android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED")
                || permission.equals("android.permission.FOREGROUND_SERVICE_PHONE_CALL")
                || permission.equals("android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE");
    }

    @ProxyMethod("checkUriPermission")
    public static class checkUriPermission extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return PERMISSION_GRANTED;
        }
    }

    
    private static boolean isStorageOrMediaPermission(String permission) {
        if (permission == null) return false;
        if (permission.equals(Manifest.permission.READ_EXTERNAL_STORAGE)
                || permission.equals(Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
            return true;
        }
        if (permission.equals(Manifest.permission.READ_MEDIA_AUDIO)
                || permission.equals(Manifest.permission.READ_MEDIA_VIDEO)
                || permission.equals(Manifest.permission.READ_MEDIA_IMAGES)
                || permission.equals("android.permission.READ_MEDIA_VISUAL")
                || permission.equals("android.permission.READ_MEDIA_AURAL")
                || permission.equals(Manifest.permission.ACCESS_MEDIA_LOCATION)) {
            return true;
        }
        if (permission.equals("android.permission.READ_MEDIA_AUDIO_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_VIDEO_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_IMAGES_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
                || permission.equals("android.permission.READ_MEDIA_AURAL_USER_SELECTED")) {
                return true;
        }
        return false;
    }

    
    @ProxyMethod("setTaskDescription")
    public static class SetTaskDescription extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ActivityManager.TaskDescription td = (ActivityManager.TaskDescription) args[1];
            args[1] = TaskDescriptionCompat.fix(td);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("setRequestedOrientation")
    public static class setRequestedOrientation extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            try {
                return method.invoke(who, args);
            } catch (Throwable e) {
                e.printStackTrace();
            }
            return 0;
        }
    }

    @ProxyMethod("registerUidObserver")
    public static class registerUidObserver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("unregisterUidObserver")
    public static class unregisterUidObserver extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("updateConfiguration")
    public static class updateConfiguration extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }
}
