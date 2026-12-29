package com.pcptoolkit.sandbox.framework.hook;

import android.util.Log;
import android.os.Build;

import java.util.HashMap;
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
import com.pcptoolkit.sandbox.framework.service.IAttributionSourceProxy;
import com.pcptoolkit.sandbox.framework.service.IAutofillManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IInputMethodManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ICredentialManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ISensitiveContentProtectionManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ISettingsSystemProxy;
import com.pcptoolkit.sandbox.framework.service.IConnectivityManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ISystemSensorManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IContentProviderProxy;
import com.pcptoolkit.sandbox.framework.service.IXiaomiAttributionSourceProxy;
import com.pcptoolkit.sandbox.framework.service.IXiaomiSettingsProxy;
import com.pcptoolkit.sandbox.framework.service.IXiaomiMiuiServicesProxy;
import com.pcptoolkit.sandbox.framework.service.IDnsResolverProxy;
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
import com.pcptoolkit.sandbox.framework.service.ContentResolverProxy;
import com.pcptoolkit.sandbox.framework.service.IWebViewUpdateServiceProxy;
import com.pcptoolkit.sandbox.framework.service.IMiuiSecurityManagerProxy;
import com.pcptoolkit.sandbox.framework.service.SystemLibraryProxy;
import com.pcptoolkit.sandbox.framework.service.ReLinkerProxy;
import com.pcptoolkit.sandbox.framework.service.MediaRecorderProxy;
import com.pcptoolkit.sandbox.framework.service.AudioRecordProxy;
import com.pcptoolkit.sandbox.framework.service.MediaRecorderClassProxy;
import com.pcptoolkit.sandbox.framework.service.SQLiteDatabaseProxy;
import com.pcptoolkit.sandbox.framework.service.ClassLoaderProxy;
import com.pcptoolkit.sandbox.framework.service.FileSystemProxy;
import com.pcptoolkit.sandbox.framework.service.GmsProxy;
import com.pcptoolkit.sandbox.framework.service.LevelDbProxy;
import com.pcptoolkit.sandbox.framework.service.DeviceIdProxy;
import com.pcptoolkit.sandbox.framework.service.GoogleAccountManagerProxy;
import com.pcptoolkit.sandbox.framework.service.AuthenticationProxy;
import com.pcptoolkit.sandbox.framework.service.AndroidIdProxy;
import com.pcptoolkit.sandbox.framework.service.AudioPermissionProxy;

import com.pcptoolkit.sandbox.framework.service.INetworkManagementServiceProxy;
import com.pcptoolkit.sandbox.framework.service.INotificationManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IPackageManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IPermissionManagerProxy;
import com.pcptoolkit.sandbox.framework.service.IPhoneSubInfoProxy;
import com.pcptoolkit.sandbox.framework.service.IPhoneSubInfoServiceProxy;
import com.pcptoolkit.sandbox.framework.service.IPowerManagerProxy;
import com.pcptoolkit.sandbox.framework.service.ApkAssetsProxy;
import com.pcptoolkit.sandbox.framework.service.ResourcesManagerProxy;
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
import com.pcptoolkit.sandbox.framework.service.ISettingsProviderProxy;
import com.pcptoolkit.sandbox.framework.service.FeatureFlagUtilsProxy;
import com.pcptoolkit.sandbox.framework.service.WorkManagerProxy;



public class HookManager {
    public static final String TAG = "HookManager";

    private static final HookManager sHookManager = new HookManager();

    private final Map<Class<?>, IInjectHook> mInjectors = new HashMap<>();

    public static HookManager get() {
        return sHookManager;
    }

    public void init() {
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
            addInjector(new ContentResolverProxy());
            addInjector(new IWebViewUpdateServiceProxy());
            addInjector(new SystemLibraryProxy());
            addInjector(new ReLinkerProxy());
            addInjector(new WorkManagerProxy());
            addInjector(new MediaRecorderProxy());
            addInjector(new AudioRecordProxy());
            addInjector(new IMiuiSecurityManagerProxy());
            addInjector(new ISettingsProviderProxy());
            addInjector(new FeatureFlagUtilsProxy());
            addInjector(new MediaRecorderClassProxy());
            addInjector(new SQLiteDatabaseProxy());
            addInjector(new ClassLoaderProxy());
            addInjector(new FileSystemProxy());
            addInjector(new GmsProxy());
            addInjector(new LevelDbProxy());
            addInjector(new DeviceIdProxy());
            addInjector(new GoogleAccountManagerProxy());
            addInjector(new AuthenticationProxy());
            addInjector(new AndroidIdProxy());
            addInjector(new AudioPermissionProxy());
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
            addInjector(new IDnsResolverProxy());
                    addInjector(new IAttributionSourceProxy());
        addInjector(new IContentProviderProxy());
        addInjector(new ISettingsSystemProxy());
        addInjector(new ISystemSensorManagerProxy());

            if (android.os.Build.VERSION.SDK_INT >= 34) {
                addInjector(new ICredentialManagerProxy());
            }
        
        
        addInjector(new IXiaomiAttributionSourceProxy());
        addInjector(new IXiaomiSettingsProxy());
        addInjector(new IXiaomiMiuiServicesProxy());
            addInjector(new IPhoneSubInfoServiceProxy());
            addInjector(new ISubServiceProxy());
            addInjector(new IPhoneSubInfoProxy());
            addInjector(new IMediaRouterServiceProxy());
            addInjector(new IPowerManagerProxy());
            
            addInjector(new IVibratorServiceProxy());
            addInjector(AppInstrumentation.get());
            
            addInjector(new IWifiManagerProxy());
            addInjector(new ApkAssetsProxy());
            addInjector(new ResourcesManagerProxy());
            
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
            
            if (BuildCompat.isL()) {
                addInjector(new IJobServiceProxy());
            }
        }
        injectAll();
    }

    public void checkEnv(Class<?> clazz) {
        IInjectHook iInjectHook = mInjectors.get(clazz);
        if (iInjectHook != null && iInjectHook.isBadEnv()) {
            Log.d(TAG, "checkEnv: " + clazz.getSimpleName() + " is bad env");
            iInjectHook.injectHook();
        }
    }

    public void checkAll() {
        for (Class<?> aClass : mInjectors.keySet()) {
            IInjectHook iInjectHook = mInjectors.get(aClass);
            if (iInjectHook != null && iInjectHook.isBadEnv()) {
                Log.d(TAG, "checkEnv: " + aClass.getSimpleName() + " is bad env");
                iInjectHook.injectHook();
            }
        }
    }

    void addInjector(IInjectHook injectHook) {
        mInjectors.put(injectHook.getClass(), injectHook);
    }

    void injectAll() {
        for (IInjectHook value : mInjectors.values()) {
            try {
                Slog.d(TAG, "hook: " + value);
                value.injectHook();
                Slog.d(TAG, "hook installed: " + value.getClass().getSimpleName());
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

    
    public boolean areCriticalHooksInstalled() {
        String[] criticalHooks = {
            "IActivityManagerProxy",
            "IPackageManagerProxy", 
            "IContentProviderProxy"
        };
        
        for (String hookName : criticalHooks) {
            boolean found = false;
            for (Class<?> hookClass : mInjectors.keySet()) {
                if (hookClass.getSimpleName().equals(hookName)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                Slog.w(TAG, "Critical hook missing: " + hookName);
                return false;
            }
        }
        
        Slog.d(TAG, "All critical hooks are installed");
        return true;
    }

    
    public void reinitializeHooks() {
        Slog.d(TAG, "Reinitializing all hooks");
        
        
        mInjectors.clear();
        
        
        init();
        
        Slog.d(TAG, "Hook reinitialization completed");
    }
}
