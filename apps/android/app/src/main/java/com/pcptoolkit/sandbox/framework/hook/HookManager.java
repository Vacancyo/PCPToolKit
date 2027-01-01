package com.pcptoolkit.sandbox.framework.hook;

import android.util.Log;
import android.os.Build;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.framework.delegate.AppInstrumentation;

import com.pcptoolkit.sandbox.framework.service.HCallbackProxy;
import com.pcptoolkit.sandbox.framework.service.IAccessibilityManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IAccountManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IActivityClientProxy;
import com.pcptoolkit.sandbox.framework.service.IActivityManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IActivityTaskManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IAlarmManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IAppOpsManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IAutofillManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IInputMethodManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ICredentialManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ISensitiveContentProtectionManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IConnectivityManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IDeviceIdentifiersPolicyProxy;
import com.pcptoolkit.sandbox.framework.service.IDevicePolicyManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IDisplayManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IFingerprintManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IGraphicsStatsProxy;
import com.pcptoolkit.sandbox.framework.service.IJobServiceProxy;
import com.pcptoolkit.sandbox.framework.service.ILauncherAppsProxy;
import com.pcptoolkit.sandbox.framework.service.ILocaleManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ILocationManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IMediaRouterServiceProxy;
import com.pcptoolkit.sandbox.framework.service.IMediaSessionManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IAudioServiceProxy;
import com.pcptoolkit.sandbox.framework.service.ISensorPrivacyManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IMiuiSecurityManagerProxy;
import com.pcptoolkit.sandbox.framework.service.GMSProxy;

import com.pcptoolkit.sandbox.framework.service.INetworkManagementServiceProxy;
import com.pcptoolkit.sandbox.framework.service.INotificationManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IPackageManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IPermissionManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IPhoneSubInfoProxy;
import com.pcptoolkit.sandbox.framework.service.IPhoneSubInfoServiceProxy;
import com.pcptoolkit.sandbox.framework.service.IPowerManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IStorageManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ISubServiceProxy;
import com.pcptoolkit.sandbox.framework.service.ITelephonyManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ITelephonyRegistryProxy;
import com.pcptoolkit.sandbox.framework.service.IUiModeManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IUserManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IVibratorServiceProxy;
import com.pcptoolkit.sandbox.framework.service.IWifiManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IWindowManagerProxy;
import com.pcptoolkit.sandbox.framework.service.context.ContentServiceStub;
import com.pcptoolkit.sandbox.framework.service.context.RestrictionsManagerStub;
import com.pcptoolkit.sandbox.framework.service.libcore.OsStub;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;

public class HookManager {
    public static final String TAG = "HookManager";

    private static final HookManager INSTANCE = new HookManager();

    private final Map<Class<?>, IInjectHook> injectors = new HashMap<>();
    private boolean initialized;
    private boolean initializing;

    public static HookManager get() {
        return INSTANCE;
    }

    public void init() {
        synchronized (this) {
            if (initialized || initializing) return;
            initializing = true;
        }
        boolean completed = false;
        try {
            String processName = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? android.app.Application.getProcessName()
                    : "unknown";
            Slog.i(TAG, "init process=" + processName
                    + " sandboxApp=" + SandboxEngine.get().isSandboxAppProcess()
                    + " server=" + SandboxEngine.get().isServerProcess());
            if (SandboxEngine.get().isSandboxAppProcess() || SandboxEngine.get().isServerProcess()) {
                addInjector(new IDisplayManagerProxy());
                addInjector(new OsStub());
                addInjector(new IActivityManagerProxy());
                addInjector(new IPackageManagerProxy());
                addInjector(new ITelephonyManagerProxy());
                addInjector(new HCallbackProxy());
                addInjector(new IAppOpsManagerProxy());
                addInjector(new INotificationManagerProxy());
                addInjector(new IAlarmManagerProxy());
                addInjector(new IInputMethodManagerProxy());
                addInjector(new ContentServiceStub());
                addInjector(new IWindowManagerProxy());
                addInjector(new IUserManagerProxy());
                addInjector(new RestrictionsManagerStub());
                addInjector(new IMediaSessionManagerProxy());
                addInjector(new IAudioServiceProxy());
                addInjector(new ISensorPrivacyManagerProxy());


                addInjector(new IMiuiSecurityManagerProxy());

                addInjector(new GMSProxy());


                addInjector(new ILocationManagerProxy());
                addInjector(new IStorageManagerProxy());
                addInjector(new ILauncherAppsProxy());
                addInjector(new ILocaleManagerProxy());
                addInjector(new IJobServiceProxy());
                addInjector(new IAccessibilityManagerProxy());
                addInjector(new ITelephonyRegistryProxy());
                addInjector(new IDevicePolicyManagerProxy());
                addInjector(new IAccountManagerProxy());
                addInjector(new IConnectivityManagerProxy());

                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    addInjector(new ICredentialManagerProxy());
                }

                addInjector(new IPhoneSubInfoServiceProxy());
                addInjector(new ISubServiceProxy());
                addInjector(new IPhoneSubInfoProxy());
                addInjector(new IMediaRouterServiceProxy());
                addInjector(new IPowerManagerProxy());
            
                addInjector(new IVibratorServiceProxy());
                addInjector(AppInstrumentation.get());
            
                addInjector(new IWifiManagerProxy());
            
                if (BuildCompat.isS()) {
                    addInjector(new IActivityClientProxy(null));
                }
            
                if (BuildCompat.isS()) {
                    addInjector(new ISensitiveContentProtectionManagerProxy());
                }
            
                if (BuildCompat.isR()) {
                    addInjector(new IPermissionManagerProxy());
                }
            
                if (BuildCompat.isQ()) {
                    addInjector(new IActivityTaskManagerProxy());
                }
            
                if (BuildCompat.isOreo()) {
                    addInjector(new IAutofillManagerProxy());
                    addInjector(new IDeviceIdentifiersPolicyProxy());
                }
            
                if (BuildCompat.isN_MR1()) {
                addInjector(new IUiModeManagerProxy());
                }
            
                if (BuildCompat.isN()) {
                    addInjector(new INetworkManagementServiceProxy());
                }
            
                if (BuildCompat.isM()) {
                    addInjector(new IFingerprintManagerProxy());
                    addInjector(new IGraphicsStatsProxy());
                }
            }
            injectAll();
            completed = true;
        } finally {
            synchronized (this) {
                initialized = completed;
                initializing = false;
            }
        }
    }

    public void checkEnv(Class<?> clazz) {
        IInjectHook iInjectHook;
        synchronized (this) {
            iInjectHook = injectors.get(clazz);
        }
        if (iInjectHook != null && iInjectHook.isBadEnv()) {
            Log.d(TAG, "checkEnv: " + clazz.getSimpleName() + " is bad env");
            iInjectHook.injectHook();
        }
    }

    public void checkAll() {
        for (IInjectHook hook : injectorSnapshot()) {
            if (hook != null && hook.isBadEnv()) {
                Log.d(TAG, "checkEnv: " + hook.getClass().getSimpleName() + " is bad env");
                hook.injectHook();
            }
        }
    }

    synchronized void addInjector(IInjectHook injectHook) {
        injectors.putIfAbsent(injectHook.getClass(), injectHook);
    }

    private synchronized List<IInjectHook> injectorSnapshot() {
        return new ArrayList<>(injectors.values());
    }

    void injectAll() {
        for (IInjectHook value : injectorSnapshot()) {
            try {
                Slog.d(TAG, "hook: " + value);
                value.injectHook();
                Slog.d(TAG, "hook attempt completed: " + value.getClass().getSimpleName());
            } catch (Exception e) {
                Slog.d(TAG, "hook error: " + value);
                
                handleHookError(value, e);
            }
        }
    }

    
    private void handleHookError(IInjectHook hook, Exception e) {
        String hookName = hook.getClass().getSimpleName();
        
        
        Slog.e(TAG, "Hook failed: " + hookName + " - " + e.getMessage(), e);
        
        
        if (hookName.contains("ActivityManager") || 
            hookName.contains("PackageManager") ||
            hookName.contains("WebView") ||
            hookName.contains("ContentProvider")) {
            
            Slog.w(TAG, "Critical hook failed: " + hookName + ", attempting recovery");
            
            try {
                
                if (hook.isBadEnv()) {
                    Slog.d(TAG, "Attempting to recover hook: " + hookName);
                    hook.injectHook();
                }
            } catch (Exception recoveryException) {
                Slog.e(TAG, "Hook recovery failed: " + hookName, recoveryException);
            }
        }
    }

    

    public void reinitializeHooks() {
        boolean ready;
        synchronized (this) {
            if (initializing) return;
            ready = initialized;
        }
        if (ready) checkAll();
        else init();
    }
}
