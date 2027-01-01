package com.pcptoolkit.sandbox.framework.service;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.text.TextUtils;
import android.os.Bundle;
import android.os.IBinder;

import java.io.File;
import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.core.env.AppSystemEnv;
import com.pcptoolkit.sandbox.compat.pvz2.Pvz2GameServiceCompat;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.framework.provider.FileProviderHandler;
import com.pcptoolkit.sandbox.proxy.record.ExternalActivityResultRecord;
import com.pcptoolkit.sandbox.proxy.record.ProxyActivityRecord;
import com.pcptoolkit.sandbox.utils.ComponentUtils;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;
import com.pcptoolkit.sandbox.compat.android.StartActivityCompat;

import static android.content.pm.PackageManager.GET_META_DATA;


public class ActivityManagerCommonProxy {
    public static final String TAG = "CommonStub";
    @ProxyMethod("startActivity")
    public static class StartActivity extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (ExternalActivityResultRecord.consumeDirectLaunch()) {
                MethodParameterUtils.replaceFirstAppPkg(args);
                return method.invoke(who, args);
            }
            MethodParameterUtils.replaceFirstAppPkg(args);
            Intent intent = getIntent(args);
            Slog.d(TAG, "Hook in : " + intent);
            assert intent != null;
            
            
            if (intent.getParcelableExtra("_B_|_target_") != null) {
                return method.invoke(who, args);
            }
            String explicitPackage = intent.getComponent() != null
                    ? intent.getComponent().getPackageName() : intent.getPackage();
            if (Pvz2GameServiceCompat.isHostXiaomiGameService(explicitPackage)) {
                launchExternalActivityForResult(intent, args);
                Slog.i(TAG, "Routing PVZ2 authorization to host game service");
                return method.invoke(who, args);
            }
            if (ComponentUtils.isRequestInstall(intent)) {
                File file = FileProviderHandler.convertFile(SandboxActivityThread.getApplication(), intent.getData());
                
                
                if (file != null && file.exists()) {
                    try {
                        PackageInfo packageInfo = SandboxEngine.getPackageManager().getPackageArchiveInfo(file.getAbsolutePath(), 0);
                        if (packageInfo != null) {
                            String packageName = packageInfo.packageName;
                            String hostPackageName = SandboxEngine.getHostPkg();
                            if (packageName.equals(hostPackageName)) {
                                Slog.w(TAG, "Blocked attempt to install PCP host app from within the sandbox: " + packageName);
                                
                                return 0;
                            }
                        }
                    } catch (Exception e) {
                        Slog.w(TAG, "Could not verify if this is the PCP host app: " + e.getMessage());
                    }
                }
                
                if (SandboxEngine.get().requestInstallPackage(file, SandboxActivityThread.getUserId())) {
                    return 0;
                }
                intent.setData(FileProviderHandler.convertFileUri(SandboxActivityThread.getApplication(), intent.getData()));
                return method.invoke(who, args);
            }
            String dataString = intent.getDataString();
            if (dataString != null && dataString.equals("package:" + SandboxActivityThread.getAppPackageName())) {
                intent.setData(Uri.parse("package:" + SandboxEngine.getHostPkg()));
            }

            ResolveInfo resolveInfo = SandboxEngine.getSandboxPackageManager().resolveActivity(
                    intent,
                    GET_META_DATA,
                    StartActivityCompat.getResolvedType(args),
                    SandboxActivityThread.getUserId());
            if (resolveInfo == null) {
                java.util.List<ResolveInfo> candidates = SandboxEngine.getSandboxPackageManager().queryIntentActivities(
                        intent,
                        GET_META_DATA,
                        StartActivityCompat.getResolvedType(args),
                        SandboxActivityThread.getUserId());
                if (candidates != null && !candidates.isEmpty()) {
                    resolveInfo = candidates.get(0);
                }
            }
            if (resolveInfo == null) {
                String origPackage = intent.getPackage();
                if (intent.getPackage() == null && intent.getComponent() == null) {
                    intent.setPackage(SandboxActivityThread.getAppPackageName());
                } else {
                    origPackage = intent.getPackage();
                }
                resolveInfo = SandboxEngine.getSandboxPackageManager().resolveActivity(
                        intent,
                        GET_META_DATA,
                        StartActivityCompat.getResolvedType(args),
                        SandboxActivityThread.getUserId());
                if (resolveInfo == null) {
                    java.util.List<ResolveInfo> candidates = SandboxEngine.getSandboxPackageManager().queryIntentActivities(
                            intent,
                            GET_META_DATA,
                            StartActivityCompat.getResolvedType(args),
                            SandboxActivityThread.getUserId());
                    if (candidates != null && !candidates.isEmpty()) {
                        resolveInfo = candidates.get(0);
                    }
                }
                if (resolveInfo == null) {
                    intent.setPackage(origPackage);

                    if (launchExternalActivityForResult(intent, args)) {
                        return method.invoke(who, args);
                    }

                    launchOpenHostActivityInOwnTaskIfNeeded(intent, args);
                    return method.invoke(who, args);
                }
            }


            intent.setExtrasClassLoader(who.getClass().getClassLoader());
            intent.setComponent(new ComponentName(resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name));
            Intent targetForManager = ProxyActivityRecord.prepareTargetForIpc(intent);
            replaceIntentArg(args, intent, targetForManager);
            SandboxEngine.getSandboxActivityManager().startActivityAms(SandboxActivityThread.getUserId(),
                    targetForManager,
                    StartActivityCompat.getResolvedType(args),
                    StartActivityCompat.getResultTo(args),
                    StartActivityCompat.getResultWho(args),
                    StartActivityCompat.getRequestCode(args),
                    StartActivityCompat.getFlags(args),
                    StartActivityCompat.getOptions(args));
            return 0;
        }

        private Intent getIntent(Object[] args) {
            int index;
            if (BuildCompat.isR()) {
                index = 3;
            } else {
                index = 2;
            }
            if (args[index] instanceof Intent) {
                return (Intent) args[index];
            }
            for (Object arg : args) {
                if (arg instanceof Intent) {
                    return (Intent) arg;
                }
            }
            return null;
        }

        private boolean launchExternalActivityForResult(Intent target, Object[] args) {
            if (target == null || args == null) {
                return false;
            }
            int requestCode = StartActivityCompat.getRequestCode(args);
            IBinder resultTo = StartActivityCompat.getResultTo(args);
            if (requestCode < 0 || resultTo == null) {
                return false;
            }
            ResolveInfo hostResolve = SandboxEngine.getContext().getPackageManager()
                    .resolveActivity(target, GET_META_DATA);
            if (hostResolve == null || hostResolve.activityInfo == null) {
                return false;
            }
            String hostPackage = hostResolve.activityInfo.packageName;
            if (hostPackage == null
                    || hostPackage.equals(SandboxEngine.getHostPkg())
                    || (AppSystemEnv.isOpenPackage(hostPackage)
                      && !Pvz2GameServiceCompat.isHostXiaomiGameService(hostPackage))) {
                return false;
            }
            Intent bridge = ExternalActivityResultRecord.createBridgeIntent(
                    target,
                    resultTo,
                    StartActivityCompat.getResultWho(args),
                    requestCode
            );
            if (bridge == null) {
                return false;
            }
            replaceIntentArg(args, target, bridge);
            stripActivityResultArgs(args, bridge);
            Slog.d(TAG, "Launching external Activity through result bridge: " + hostPackage);
            return true;
        }

        private void launchOpenHostActivityInOwnTaskIfNeeded(Intent intent, Object[] args) {
            ResolveInfo hostResolve = SandboxEngine.getContext().getPackageManager()
                    .resolveActivity(intent, GET_META_DATA);
            if (hostResolve == null || hostResolve.activityInfo == null) {
                return;
            }
            if (!AppSystemEnv.isOpenPackage(hostResolve.activityInfo.packageName)) {
                return;
            }
            if (Pvz2GameServiceCompat.isHostXiaomiGameService(hostResolve.activityInfo.packageName)) {
                // Keep the task and result routing selected by the Xiaomi login SDK.
                return;
            }

            int requestCode = StartActivityCompat.getRequestCode(args);
            if (requestCode >= 0) {
                return;
            }

            intent.setComponent(new ComponentName(
                    hostResolve.activityInfo.packageName,
                    hostResolve.activityInfo.name));

            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK);

            // Clear any "for result" linkage (resultTo/resultWho/requestCode). Index ordering can
            // vary across framework versions, so prefer a best-effort scan after the Intent.
            stripActivityResultArgs(args, intent);
            Slog.d(TAG, "Launching open host activity in separate task: " + intent.getComponent());
        }

        private void replaceIntentArg(Object[] args, Intent oldIntent, Intent newIntent) {
            if (args == null || newIntent == null) {
                return;
            }
            for (int i = 0; i < args.length; i++) {
                if (args[i] == oldIntent) {
                    args[i] = newIntent;
                    return;
                }
            }
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Intent) {
                    args[i] = newIntent;
                    return;
                }
            }
        }

        private void stripActivityResultArgs(Object[] args, Intent intent) {
            if (args == null || intent == null) {
                return;
            }

            int intentIndex = -1;
            for (int i = 0; i < args.length; i++) {
                if (args[i] == intent) {
                    intentIndex = i;
                    break;
                }
            }
            if (intentIndex < 0) {
                for (int i = 0; i < args.length; i++) {
                    if (args[i] instanceof Intent) {
                        intentIndex = i;
                        break;
                    }
                }
            }
            if (intentIndex < 0) {
                return;
            }

            boolean clearedResultTo = false;
            boolean clearedResultWho = false;
            boolean clearedRequestCode = false;
            for (int i = intentIndex + 1; i < args.length; i++) {
                Object arg = args[i];
                if (!clearedResultTo && arg instanceof IBinder) {
                    args[i] = null;
                    clearedResultTo = true;
                    continue;
                }
                if (clearedResultTo && !clearedResultWho && arg instanceof String) {
                    String resultWho = (String) arg;
                    if (!TextUtils.isEmpty(resultWho)) {
                        args[i] = null;
                        clearedResultWho = true;
                    }
                    continue;
                }
                if (clearedResultTo && !clearedRequestCode && arg instanceof Integer) {
                    args[i] = -1;
                    clearedRequestCode = true;
                    break;
                }
            }
        }
    }

    @ProxyMethod("startActivities")
    public static class StartActivities extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            int index = getIntents();
            Intent[] intents = (Intent[]) args[index++];
            String[] resolvedTypes = (String[]) args[index++];
            IBinder resultTo = (IBinder) args[index++];
            Bundle options = (Bundle) args[index];
            
            if (!ComponentUtils.isSelf(intents)) {
                return method.invoke(who, args);
            }

            for (Intent intent : intents) {
                intent.setExtrasClassLoader(who.getClass().getClassLoader());
            }
            return SandboxEngine.getSandboxActivityManager().startActivities(SandboxActivityThread.getUserId(),
                    intents, resolvedTypes, resultTo, options);
        }

        public int getIntents() {
            if (BuildCompat.isR()) {
                return 3;
            }
            return 2;
        }
    }

    @ProxyMethod("startIntentSenderForResult")
    public static class StartIntentSenderForResult extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("activityResumed")
    public static class ActivityResumed extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            SandboxEngine.getSandboxActivityManager().onActivityResumed((IBinder) args[0]);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("activityDestroyed")
    public static class ActivityDestroyed extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            SandboxEngine.getSandboxActivityManager().onActivityDestroyed((IBinder) args[0]);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("finishActivity")
    public static class FinishActivity extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            SandboxEngine.getSandboxActivityManager().onFinishActivity((IBinder) args[0]);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getAppTasks")
    public static class GetAppTasks extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethod("getCallingPackage")
    public static class GetCallingPackage extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return SandboxEngine.getSandboxActivityManager().getCallingPackage((IBinder) args[0], SandboxActivityThread.getUserId());
        }
    }

    @ProxyMethod("getCallingActivity")
    public static class GetCallingActivity extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return SandboxEngine.getSandboxActivityManager().getCallingActivity((IBinder) args[0], SandboxActivityThread.getUserId());
        }
    }
}
