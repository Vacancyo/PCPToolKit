// Modified for PCP integration: use the host app resource namespace.
package com.pcptoolkit.sandbox;

import com.pcptoolkit.app.R;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThread;
import me.weishu.reflection.Reflection;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.app.LauncherActivity;
import com.pcptoolkit.sandbox.app.configuration.AppLifecycleCallback;
import com.pcptoolkit.sandbox.app.configuration.ClientConfiguration;
import com.pcptoolkit.sandbox.core.GmsCore;
import com.pcptoolkit.sandbox.core.NativeCore;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.DaemonService;
import com.pcptoolkit.sandbox.core.system.ServiceManager;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserInfo;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.entity.pm.InstallResult;

import com.pcptoolkit.sandbox.framework.delegate.ContentProviderDelegate;
import com.pcptoolkit.sandbox.framework.client.SandboxActivityManager;
import com.pcptoolkit.sandbox.framework.client.SandboxJobManager;
import com.pcptoolkit.sandbox.framework.client.SandboxPackageManager;
import com.pcptoolkit.sandbox.framework.client.SandboxStorageManager;
import com.pcptoolkit.sandbox.framework.client.SandboxUserManager;

import com.pcptoolkit.sandbox.framework.hook.HookManager;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.ShellUtils;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;
import com.pcptoolkit.sandbox.compat.android.BundleCompat;

import com.pcptoolkit.sandbox.utils.provider.ProviderCall;
import com.pcptoolkit.sandbox.utils.StoragePermissionHelper;
import com.pcptoolkit.sandbox.utils.ContextWrapperHook;
import com.pcptoolkit.sandbox.core.CrashHandler;



@SuppressLint({"StaticFieldLeak", "NewApi"})
@SuppressWarnings({"unchecked", "deprecation"})
public class SandboxEngine extends ClientConfiguration {
    public static final String TAG = "SandboxEngine";

    private static final int ANDROID_UID_PER_USER_RANGE = 100000;

    private static final SandboxEngine sSandboxEngine = new SandboxEngine();
    private static Context sContext;
    
    
    static {
        installSystemHooks();
    }

    private ProcessType mProcessType;
    private final Map<String, IBinder> mServices = new HashMap<>();
    private Thread.UncaughtExceptionHandler mExceptionHandler;
    private ClientConfiguration mClientConfiguration;
    private final List<AppLifecycleCallback> mAppLifecycleCallbacks = new ArrayList<>();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final int mHostUid = Process.myUid();
    private final int mHostUserId = mHostUid / ANDROID_UID_PER_USER_RANGE;

    private boolean mServicesInitialized = false;
    private long mLastServiceInitAttempt = 0;
    private static final long SERVICE_INIT_TIMEOUT_MS = 10000; 
    
    
    private final List<Runnable> mServiceAvailableCallbacks = new ArrayList<>();
    private final Object mServiceCallbackLock = new Object();

    
    private int mCurrentAppUid = -1;
    private String mCurrentAppPackage = null;
    private boolean mIsSandboxedEnvironment = false;
    private String mProcessName;

    public static SandboxEngine get() {
        return sSandboxEngine;
    }

    public Handler getHandler() {
        return mHandler;
    }

    public static PackageManager getPackageManager() {
        return sContext.getPackageManager();
    }

    public static String getHostPkg() {
        return get().getHostPackageName();
    }

    public static int getHostUid() {
        return get().mHostUid;
    }

    public static int getHostUserId() {
        return get().mHostUserId;
    }

    public static Context getContext() {
        return sContext;
    }

    public Thread.UncaughtExceptionHandler getExceptionHandler() {
        return mExceptionHandler;
    }

    public void setExceptionHandler(Thread.UncaughtExceptionHandler exceptionHandler) {
        mExceptionHandler = exceptionHandler;
    }

    
    public void setCurrentAppUid(int uid, String packageName) {
        mCurrentAppUid = uid;
        mCurrentAppPackage = packageName;
        
        
        if (uid != mHostUid && uid > Process.FIRST_APPLICATION_UID && uid < Process.LAST_APPLICATION_UID) {
            mIsSandboxedEnvironment = true;
            Slog.d("SandboxEngine", "Detected sandboxed environment for " + packageName + " with UID: " + uid);
        }
    }

    public int getCurrentAppUid() {
        return mCurrentAppUid > 0 ? mCurrentAppUid : mHostUid;
    }

    public String getCurrentAppPackage() {
        return mCurrentAppPackage != null ? mCurrentAppPackage : getHostPackageName();
    }

    public boolean isSandboxedEnvironment() {
        return mIsSandboxedEnvironment;
    }

    
    public int resolveUidForOperation(int originalUid, String operation) {
        try {
            
            if (originalUid > 0 && originalUid < Process.FIRST_APPLICATION_UID) {
                return originalUid;
            }
            
            
            if (originalUid > Process.LAST_APPLICATION_UID) {
                return originalUid;
            }

            
            if (mIsSandboxedEnvironment && mCurrentAppUid > 0) {
                Slog.d("SandboxEngine", "Resolving UID for " + operation + ": " + originalUid + " -> " + mCurrentAppUid);
                return mCurrentAppUid;
            }

            
            return originalUid;
        } catch (Exception e) {
            Slog.e("SandboxEngine", "Error resolving UID for " + operation + ": " + e.getMessage());
            return originalUid;
        }
    }

    public boolean areServicesAvailable() {
        if (mServicesInitialized) {
            return true;
        }
        
        try {
            
            if (isMainProcess() && !isSandboxServiceRunning()) {
                Slog.w(TAG, "Sandbox service process not running, starting it and using fallback services...");
                startSandboxService();
                
                
                String[] serviceNames = {
                    ServiceManager.ACTIVITY_MANAGER,
                    ServiceManager.PACKAGE_MANAGER,
                    ServiceManager.STORAGE_MANAGER,
                    ServiceManager.USER_MANAGER,
                    ServiceManager.JOB_MANAGER,

                    ServiceManager.ACCOUNT_MANAGER,
                    ServiceManager.LOCATION_MANAGER,
                    ServiceManager.NOTIFICATION_MANAGER
                };
                
                for (String serviceName : serviceNames) {
                    try {
                        IBinder service = createFallbackService(serviceName);
                        if (service != null) {
                            mServices.put(serviceName, service);
                        }
                    } catch (Exception e) {
                        Slog.w(TAG, "Failed to create fallback service: " + serviceName, e);
                    }
                }
                
                mServicesInitialized = true;
                Slog.d(TAG, "Services initialized with fallbacks");
                
                notifyServiceAvailableCallbacks();
                return true;
            }
            
            
            String[] serviceNames = {
                ServiceManager.ACTIVITY_MANAGER,
                ServiceManager.PACKAGE_MANAGER,
                ServiceManager.STORAGE_MANAGER,
                ServiceManager.USER_MANAGER,
                ServiceManager.JOB_MANAGER,

                ServiceManager.ACCOUNT_MANAGER,
                ServiceManager.LOCATION_MANAGER,
                ServiceManager.NOTIFICATION_MANAGER
            };
            
            for (String serviceName : serviceNames) {
                try {
                    getServiceInternal(serviceName);
                } catch (Exception e) {
                    Slog.w(TAG, "Failed to initialize service: " + serviceName + ", trying fallback", e);
                    
                    IBinder fallbackService = createFallbackService(serviceName);
                    if (fallbackService != null) {
                        mServices.put(serviceName, fallbackService);
                    }
                }
            }
            
            Slog.d(TAG, "Services initialized successfully");
            mServicesInitialized = true;
            
            notifyServiceAvailableCallbacks();
        } catch (Exception e) {
            Slog.e(TAG, "Failed to initialize services, using fallbacks: " + e.getMessage());
            
            try {
                String[] serviceNames = {
                    ServiceManager.ACTIVITY_MANAGER,
                    ServiceManager.PACKAGE_MANAGER,
                    ServiceManager.STORAGE_MANAGER,
                    ServiceManager.USER_MANAGER,
                    ServiceManager.JOB_MANAGER,

                    ServiceManager.ACCOUNT_MANAGER,
                    ServiceManager.LOCATION_MANAGER,
                    ServiceManager.NOTIFICATION_MANAGER
                };
                
                for (String serviceName : serviceNames) {
                    try {
                        IBinder service = createFallbackService(serviceName);
                        if (service != null) {
                            mServices.put(serviceName, service);
                        }
                    } catch (Exception fallbackEx) {
                        Slog.w(TAG, "Failed to create fallback service: " + serviceName, fallbackEx);
                    }
                }
                
                mServicesInitialized = true;
                Slog.d(TAG, "Services initialized with fallbacks after error");
                
                notifyServiceAvailableCallbacks();
                return true;
            } catch (Exception fallbackEx) {
                Slog.e(TAG, "Failed to create fallback services", fallbackEx);
                mServicesInitialized = false;
                return false;
            }
        }
        return true;
    }

    public IBinder getService(String name) {
        if (!areServicesAvailable()) {
            Slog.w(TAG, "Services not available, skipping service request: " + name);
            return null;
        }
        
        return getServiceInternal(name);
    }
    
    private IBinder getServiceInternal(String name) {
        IBinder binder = mServices.get(name);
        if (binder != null && binder.isBinderAlive()) {
            return binder;
        }
        
        
        
        if (isMainProcess() && !isSandboxServiceRunning()) {
            Slog.w(TAG, "Main process trying to access service " + name + " but sandbox service process not running, starting it...");
            startSandboxService();
            
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        
        
        long startTime = System.currentTimeMillis();
        long timeout = 3000; 
        
        try {
            Bundle bundle = new Bundle();
            bundle.putString("_B_|_server_name_", name);
            
            
            Bundle vm = null;
            try {
                vm = ProviderCall.callSafely(ProxyManifest.getBindProvider(), "VM", null, bundle);
            } catch (Exception e) {
                
                if (System.currentTimeMillis() - startTime > timeout) {
                    Slog.w(TAG, "Provider call timeout for service: " + name + ", using fallback");
                    return createFallbackService(name);
                }
                throw e;
            }
            
            if (vm == null) {
                Slog.w(TAG, "Provider call returned null for service: " + name);
                
                return createFallbackService(name);
            }
            
            binder = BundleCompat.getBinder(vm, "_B_|_server_");
            Slog.d(TAG, "getService: " + name + ", " + binder);
            if (binder != null) {
                mServices.put(name, binder);
            } else {
                Slog.w(TAG, "Failed to get binder for service: " + name);
                
                return createFallbackService(name);
            }
            return binder;
        } catch (Exception e) {
            Slog.e(TAG, "Error getting service: " + name + ", creating fallback: " + e.getMessage());
            return createFallbackService(name);
        }
    }
    
    
    private IBinder createFallbackService(String name) {
        try {
            
            
            Slog.w(TAG, "No fallback available for service: " + name + " (avoiding circular dependency)");
            return null;
        } catch (Exception e) {
            Slog.e(TAG, "Error creating fallback service for " + name, e);
            return null;
        }
    }
    

    
    
    private boolean isSandboxServiceRunning() {
        try {
            
            Bundle testBundle = new Bundle();
            testBundle.putString("_B_|_server_name_", "test");
            
            
            try {
                Bundle result = ProviderCall.callSafely(ProxyManifest.getBindProvider(), "VM", null, testBundle);
                if (result != null) {
                    Slog.d(TAG, "Sandbox service process is running - SystemCallProvider accessible");
                    return true;
                }
            } catch (Exception e) {
                Slog.w(TAG, "Provider call failed: " + e.getMessage());
            }
            
            
            try {
                String authority = ProxyManifest.getBindProvider();
                if (authority != null && !authority.isEmpty()) {
                    
                    android.content.pm.ProviderInfo providerInfo = getContext().getPackageManager()
                        .resolveContentProvider(authority, 0);
                    if (providerInfo != null) {
                        Slog.d(TAG, "Provider exists but call failed - sandbox service process may be starting");
                        return false; 
                    }
                }
            } catch (Exception e) {
                Slog.w(TAG, "Provider resolution failed: " + e.getMessage());
            }
            
            
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) getContext()
                    .getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    for (android.app.ActivityManager.RunningServiceInfo service : am.getRunningServices(Integer.MAX_VALUE)) {
                        if (service.service.getClassName().contains("DaemonService")) {
                            Slog.d(TAG, "DaemonService is running - sandbox service process active");
                            return true;
                        }
                    }
                }
            } catch (Exception e) {
                Slog.w(TAG, "Service check failed: " + e.getMessage());
            }
            
            Slog.d(TAG, "Sandbox service process is not running");
            return false;
            
        } catch (Exception e) {
            Slog.w(TAG, "Error checking sandbox service process status: " + e.getMessage());
            return false;
        }
    }
    
    
    private void startSandboxService() {
        try {
            Slog.d(TAG, "Starting sandbox service process...");
            
            
            if (!isValidProcessState()) {
                Slog.w(TAG, "Process state is invalid, delaying service start");
                
                scheduleDelayedServiceStart();
                return;
            }
            
            
            Intent intent = new Intent();
            intent.setClass(getContext(), DaemonService.class);
            
            
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            
            boolean serviceStarted = false;
            int maxRetries = 3;
            
            for (int retry = 0; retry < maxRetries && !serviceStarted; retry++) {
                try {
                    if (retry > 0) {
                        Slog.d(TAG, "Retry attempt " + (retry + 1) + " for starting DaemonService");
                        
                        if (retry == 1) {
                            
                            Slog.d(TAG, "First retry - continuing immediately");
                        } else {
                            
                            scheduleDelayedRetry(intent, retry);
                            return;
                        }
                    }
                    
                    if (BuildCompat.isOreo()) {
                        getContext().startForegroundService(intent);
                        Slog.d(TAG, "Started DaemonService as foreground service");
                        serviceStarted = true;
                    } else {
                        getContext().startService(intent);
                        Slog.d(TAG, "Started DaemonService as regular service");
                        serviceStarted = true;
                    }
                    
                } catch (SecurityException e) {
                    if (e.getMessage() != null && e.getMessage().contains("MissingForegroundServiceTypeException")) {
                        Slog.w(TAG, "Foreground service type missing, falling back to regular service");
                        try {
                            getContext().startService(intent);
                            Slog.d(TAG, "Started DaemonService as regular service (fallback)");
                            serviceStarted = true;
                        } catch (Exception fallbackEx) {
                            Slog.e(TAG, "Failed to start DaemonService even as regular service: " + fallbackEx.getMessage(), fallbackEx);
                            handleServiceStartFailure(retry, maxRetries, e);
                        }
                    } else if (e.getMessage() != null && e.getMessage().contains("process is bad")) {
                        Slog.w(TAG, "Process is bad, attempting to recover and retry");
                        handleProcessBadError(retry, maxRetries);
                    } else {
                        Slog.e(TAG, "Security exception starting DaemonService: " + e.getMessage(), e);
                        handleServiceStartFailure(retry, maxRetries, e);
                    }
                } catch (Exception e) {
                    Slog.e(TAG, "Failed to start DaemonService: " + e.getMessage(), e);
                    handleServiceStartFailure(retry, maxRetries, e);
                }
            }
            
            if (!serviceStarted) {
                Slog.e(TAG, "Failed to start DaemonService after " + maxRetries + " attempts");
                
                tryAlternativeStartupMethods();
                return;
            }
            
            
            scheduleProviderCheck();
            
            Slog.d(TAG, "Started DaemonService to initialize sandbox service process");
        } catch (Exception e) {
            Slog.e(TAG, "Failed to start sandbox service process", e);
            
            scheduleDelayedServiceStart();
        }
    }
    
    
    private boolean isValidProcessState() {
        try {
            
            if (getContext() == null) {
                Slog.w(TAG, "Context is null, process state invalid");
                return false;
            }
            
            
            if (!isMainProcess()) {
                Slog.w(TAG, "Not in main process, skipping service start");
                return false;
            }
            
            
            try {
                getContext().getPackageName();
            } catch (Exception e) {
                Slog.w(TAG, "Package name access failed, process state invalid: " + e.getMessage());
                return false;
            }
            
            return true;
        } catch (Exception e) {
            Slog.w(TAG, "Process state validation failed: " + e.getMessage());
            return false;
        }
    }
    
    
    private void scheduleDelayedRetry(Intent intent, int retry) {
        try {
            int delayMs = 1000 * retry;
            Slog.d(TAG, "Scheduling delayed retry in " + delayMs + "ms");
            
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        Slog.d(TAG, "Executing delayed retry for DaemonService");
                        if (BuildCompat.isOreo()) {
                            getContext().startForegroundService(intent);
                        } else {
                            getContext().startService(intent);
                        }
                        Slog.d(TAG, "Delayed retry successful");
                    } catch (Exception e) {
                        Slog.e(TAG, "Delayed retry failed: " + e.getMessage());
                        
                        tryAlternativeStartupMethods();
                    }
                }
            }, delayMs);
            
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule delayed retry: " + e.getMessage());
            
            tryAlternativeStartupMethods();
        }
    }
    
    
    private void scheduleProviderCheck() {
        try {
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        
                        Bundle testBundle = new Bundle();
                        testBundle.putString("_B_|_server_name_", "test");
                        Bundle result = ProviderCall.callSafely(ProxyManifest.getBindProvider(), "VM", null, testBundle);
                        if (result != null) {
                            Slog.d(TAG, "Sandbox service process started successfully, SystemCallProvider is accessible");
                        } else {
                            Slog.w(TAG, "Sandbox service process started but SystemCallProvider is not accessible yet");
                        }
                    } catch (Exception e) {
                        Slog.w(TAG, "SystemCallProvider not accessible yet, will retry later: " + e.getMessage());
                    }
                }
            }, 1000); 
            
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule provider check: " + e.getMessage());
        }
    }
    
    
    private void handleServiceStartFailure(int retry, int maxRetries, Exception e) {
        if (retry < maxRetries - 1) {
            Slog.w(TAG, "Service start failed, will retry. Attempt " + (retry + 1) + " of " + maxRetries);
        } else {
            Slog.e(TAG, "Service start failed after " + maxRetries + " attempts: " + e.getMessage());
            
            tryAlternativeStartupMethods();
        }
    }
    
    
    private void handleProcessBadError(int retry, int maxRetries) {
        if (retry < maxRetries - 1) {
            Slog.w(TAG, "Process is bad, attempting recovery. Attempt " + (retry + 1) + " of " + maxRetries);
            
            
            try {
                
                scheduleProcessRecovery(retry, maxRetries);
                
            } catch (Exception e) {
                Slog.w(TAG, "Process recovery failed: " + e.getMessage());
            }
        } else {
            Slog.e(TAG, "Process recovery failed after " + maxRetries + " attempts");
            
            tryAlternativeStartupMethods();
        }
    }
    
    
    private void scheduleProcessRecovery(int retry, int maxRetries) {
        try {
            int delayMs = 2000; 
            Slog.d(TAG, "Scheduling process recovery in " + delayMs + "ms");
            
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        Slog.d(TAG, "Executing process recovery");
                        
                        refreshProcessContext();
                        
                        
                        if (isMainProcess() && !isSandboxServiceRunning()) {
                            startSandboxService();
                        }
                        
                    } catch (Exception e) {
                        Slog.w(TAG, "Process recovery execution failed: " + e.getMessage());
                    }
                }
            }, delayMs);
            
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule process recovery: " + e.getMessage());
        }
    }
    
    
    private void tryAlternativeStartupMethods() {
        Slog.w(TAG, "Trying alternative startup methods...");
        
        try {
            
            Context alternativeContext = getAlternativeContext();
            if (alternativeContext != null) {
                Intent intent = new Intent();
                intent.setClass(alternativeContext, DaemonService.class);
                alternativeContext.startService(intent);
                Slog.d(TAG, "Alternative context startup successful");
                return;
            }
        } catch (Exception e) {
            Slog.w(TAG, "Alternative context startup failed: " + e.getMessage());
        }
        
        try {
            
            Context appContext = getContext().getApplicationContext();
            if (appContext != null && appContext != getContext()) {
                Intent intent = new Intent();
                intent.setClass(appContext, DaemonService.class);
                appContext.startService(intent);
                Slog.d(TAG, "Application context startup successful");
                return;
            }
        } catch (Exception e) {
            Slog.w(TAG, "Application context startup failed: " + e.getMessage());
        }
        
        Slog.e(TAG, "All alternative startup methods failed");
    }
    
    
    private Context getAlternativeContext() {
        try {
            
            Context appContext = getContext().getApplicationContext();
            if (appContext != null) {
                return appContext;
            }
        } catch (Exception e) {
            Slog.w(TAG, "Failed to get application context: " + e.getMessage());
        }
        
        return null;
    }
    
    
    private void refreshProcessContext() {
        try {
            
            
            Slog.d(TAG, "Attempting to refresh process context");
            
            
            
        } catch (Exception e) {
            Slog.w(TAG, "Context refresh failed: " + e.getMessage());
        }
    }
    
    
    private void scheduleDelayedServiceStart() {
        try {
            
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    Slog.d(TAG, "Executing delayed service start");
                    if (isMainProcess() && !isSandboxServiceRunning()) {
                        startSandboxService();
                    }
                }
            }, 5000); 
            
            Slog.d(TAG, "Scheduled delayed service start in 5 seconds");
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule delayed service start: " + e.getMessage());
        }
    }
    
    
    public void ensureSandboxServiceInitialized() {
        if (isMainProcess() && !isSandboxServiceRunning()) {
            Slog.w(TAG, "Ensuring sandbox service process is initialized...");
            startSandboxService();
            
            
            int maxRetries = 5;
            int retryCount = 0;
            while (retryCount < maxRetries && !isSandboxServiceRunning()) {
                try {
                    Thread.sleep(500);
                    retryCount++;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            if (isSandboxServiceRunning()) {
                Slog.d(TAG, "Sandbox service process initialized successfully");
            } else {
                Slog.w(TAG, "Sandbox service process failed to initialize, using fallback services");
            }
        }
    }

    public void doAttachBaseContext(Context context,
                                   ClientConfiguration clientConfiguration) {
        sContext = context;
        mClientConfiguration = clientConfiguration;

        final String processName = getProcessName(context);
        mProcessName = processName;
        if (processName.equals(SandboxEngine.getHostPkg())) {
            mProcessType = ProcessType.Main;
            startLogcat();
        } else if (processName.endsWith(getContext().getString(R.string.sandbox_service_process))) {
            mProcessType = ProcessType.Server;
        } else {
            mProcessType = ProcessType.SandboxAppClient;
        }

        Slog.i(TAG, "Process detected: name=" + processName + ", hostPkg=" + SandboxEngine.getHostPkg() + ", type=" + mProcessType);

        try {
            setEssentialProperties(context, clientConfiguration, mProcessType == ProcessType.Main);

            if (mProcessType == ProcessType.Main) {
                Slog.i(TAG, "Main process: skipped native sandbox resource/hideapi hooks");
            }

            try {
                Class<?> windowManagerClass = Class.forName("android.view.WindowManager");
                Field ignoreLeaksField = windowManagerClass.getDeclaredField("mIgnoreWindowLeaks");
                ignoreLeaksField.setAccessible(true);

            } catch (Exception e) {
                Slog.w(TAG, "Could not access WindowManager leak field: " + e.getMessage());
            }

        } catch (Exception e) {
            Slog.w(TAG, "Failed to set essential properties: " + e.getMessage());
        }

        installSystemHooks();
        initNotificationManager();
        if (SandboxEngine.get().isSandboxAppProcess()) {
            SandboxEnvironment.load();
            if (processName.endsWith("p0")) {

            }

        }
        if (isServerProcess()) {
            if (clientConfiguration.isEnableDaemonService()) {
                try {
                    
                    if (!isValidProcessState()) {
                        Slog.w(TAG, "Server process state is invalid, delaying service start");
                        
                        scheduleDelayedServerServiceStart();
                        return;
                    }
                    
                    Intent intent = new Intent();
                    intent.setClass(getContext(), DaemonService.class);
                    
                    
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    
                    boolean serviceStarted = false;
                    int maxRetries = 3;
                    
                    for (int retry = 0; retry < maxRetries && !serviceStarted; retry++) {
                        try {
                            if (retry > 0) {
                                Slog.d(TAG, "Retry attempt " + (retry + 1) + " for starting DaemonService in server process");
                                
                                if (retry == 1) {
                                    
                                    Slog.d(TAG, "First retry for server process - continuing immediately");
                                } else {
                                    
                                    scheduleDelayedServerRetry(intent, retry);
                                    return;
                                }
                            }
                            
                            if (BuildCompat.isOreo()) {
                                getContext().startForegroundService(intent);
                                Slog.d(TAG, "Started DaemonService as foreground service in server process");
                                serviceStarted = true;
                            } else {
                                getContext().startService(intent);
                                Slog.d(TAG, "Started DaemonService as regular service in server process");
                                serviceStarted = true;
                            }
                            
                        } catch (SecurityException e) {
                            if (e.getMessage() != null && e.getMessage().contains("MissingForegroundServiceTypeException")) {
                                Slog.w(TAG, "Foreground service type missing in server process, falling back to regular service");
                                try {
                                    getContext().startService(intent);
                                    Slog.d(TAG, "Started DaemonService as regular service in server process (fallback)");
                                    serviceStarted = true;
                                } catch (Exception fallbackEx) {
                                    Slog.e(TAG, "Failed to start DaemonService in server process even as regular service: " + fallbackEx.getMessage(), fallbackEx);
                                    handleServerServiceStartFailure(retry, maxRetries, fallbackEx);
                                }
                            } else if (e.getMessage() != null && e.getMessage().contains("process is bad")) {
                                Slog.w(TAG, "Server process is bad, attempting to recover and retry");
                                handleServerProcessBadError(retry, maxRetries);
                            } else {
                                Slog.e(TAG, "Security exception starting DaemonService in server process: " + e.getMessage(), e);
                                handleServerServiceStartFailure(retry, maxRetries, e);
                            }
                        } catch (Exception e) {
                            Slog.e(TAG, "Failed to start DaemonService in server process: " + e.getMessage(), e);
                            handleServerServiceStartFailure(retry, maxRetries, e);
                        }
                    }
                    
                    if (!serviceStarted) {
                        Slog.e(TAG, "Failed to start DaemonService in server process after " + maxRetries + " attempts");
                        
                        tryAlternativeServerStartupMethods();
                    }
                    
                } catch (Exception e) {
                    Slog.e(TAG, "Unexpected error starting DaemonService in server process: " + e.getMessage(), e);
                    
                    scheduleDelayedServerServiceStart();
                }
            }
        }
        
        
        
        HookManager.get().init();
    }

    public void doCreate() {
        
        installSystemHooks();
        
        
        long startTime = System.currentTimeMillis();
        long maxInitTime = 10000; 
        
        try {
            
            ensureSandboxServiceInitialized();
            
            
            if (System.currentTimeMillis() - startTime > maxInitTime) {
                Slog.w(TAG, "Initialization timeout exceeded, proceeding with fallback services");
            }
            
            ensureProperInitialization();
            
            
            if (isSandboxAppProcess()) {
                ContentProviderDelegate.init();
            }
            if (!isServerProcess()) {
                
                try {
                    ServiceManager.initServiceClients();
                } catch (Exception e) {
                    Slog.w(TAG, "Failed to initialize ServiceManager, continuing with fallback: " + e.getMessage());
                }
                
                
                getSandboxPackageManager().resetTransactionThrottler();
            }
            
            long totalTime = System.currentTimeMillis() - startTime;
            Slog.d(TAG, "PCP Sandbox initialization completed in " + totalTime + "ms");
            
        } catch (Exception e) {
            long totalTime = System.currentTimeMillis() - startTime;
            Slog.e(TAG, "PCP Sandbox initialization failed after " + totalTime + "ms", e);
            
            
            try {
                if (!isServerProcess()) {
                    ServiceManager.initServiceClients();
                }
            } catch (Exception fallbackEx) {
                Slog.e(TAG, "Fallback initialization also failed", fallbackEx);
            }
        }
    }

    public static Object mainThread() {
        return MirrorActivityThread.get().currentActivityThread();
    }

    public void startActivity(Intent intent, int userId) {
        startActivityResult(intent, userId);
    }

    /** 返回启动请求是否已成功送达（LauncherActivity 已打开或服务端已接受）；不代表游戏已运行。 */
    public boolean startActivityResult(Intent intent, int userId) {
        if (mClientConfiguration.isEnableLauncherActivity()) {
            return LauncherActivity.launch(intent, userId);
        } else {
            return getSandboxActivityManager().startActivityDispatch(intent, userId);
        }
    }

    public static SandboxJobManager getSandboxJobManager() {
        return SandboxJobManager.get();
    }

    public static SandboxPackageManager getSandboxPackageManager() {
        return SandboxPackageManager.get();
    }

    public static SandboxActivityManager getSandboxActivityManager() {
        return SandboxActivityManager.get();
    }

    public static SandboxStorageManager getSandboxStorageManager() {
        return SandboxStorageManager.get();
    }
    
    
    
    
    public boolean hasStoragePermission() {
        return StoragePermissionHelper.hasStoragePermission(sContext);
    }
    
    
    public boolean hasAllFilesAccess() {
        return StoragePermissionHelper.hasAllFilesAccess();
    }
    
    
    public boolean hasFullFileAccess() {
        return StoragePermissionHelper.hasFullFileAccess(sContext);
    }
    
    
    public void requestStoragePermission(android.app.Activity activity) {
        StoragePermissionHelper.requestStoragePermission(activity);
    }
    
    
    public void requestAllFilesAccess(android.app.Activity activity) {
        StoragePermissionHelper.requestAllFilesAccess(activity);
    }
    
    
    public void requestFullFileAccess(android.app.Activity activity) {
        StoragePermissionHelper.requestFullFileAccess(activity);
    }
    
    
    public boolean handleStoragePermissionResult(android.app.Activity activity, int requestCode, 
            String[] permissions, int[] grantResults) {
        return StoragePermissionHelper.handlePermissionResult(activity, requestCode, permissions, grantResults);
    }
    
    
    public boolean handleAllFilesAccessResult(int requestCode) {
        return StoragePermissionHelper.handleAllFilesAccessResult(requestCode);
    }
    
    
    public static int getStoragePermissionRequestCode() {
        return StoragePermissionHelper.REQUEST_CODE_STORAGE_PERMISSION;
    }
    
    public static int getAllFilesAccessRequestCode() {
        return StoragePermissionHelper.REQUEST_CODE_MANAGE_STORAGE;
    }

    public boolean launchApk(String packageName, int userId) {
        onBeforeMainLaunchApk(packageName, userId);
        
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!hasAllFilesAccess()) {
                Slog.w(TAG, "All files access not granted for launching: " + packageName);
                
                for (AppLifecycleCallback callback : mAppLifecycleCallbacks) {
                    if (callback.onStoragePermissionNeeded(packageName, userId)) {
                        
                        Slog.d(TAG, "Launch cancelled - host app handling permission request");
                        return false;
                    }
                }
                
                Slog.w(TAG, "Launching without all files access - some file operations may fail");
            }
        }

        Intent launchIntentForPackage = getSandboxPackageManager().getLaunchIntentForPackage(packageName, userId);
        if (launchIntentForPackage == null) {
            return false;
        }
        return startActivityResult(launchIntentForPackage, userId);
    }
    public boolean isInstalled(String packageName, int userId) {
        return getSandboxPackageManager().isInstalled(packageName, userId);
    }

    public void uninstallPackageAsUser(String packageName, int userId) {
        getSandboxPackageManager().uninstallPackageAsUser(packageName, userId);
    }

    public void uninstallPackage(String packageName) {
        getSandboxPackageManager().uninstallPackage(packageName);
    }

    public InstallResult installPackageAsUser(String packageName, int userId) {
        try {
            
            if (packageName.equals(getHostPkg())) {
                return new InstallResult().installError("Cannot clone the PCP host app from within the sandbox. This would create infinite recursion and is not allowed for security reasons.");
            }
            
            PackageInfo packageInfo = getPackageManager().getPackageInfo(packageName, 0);
            return getSandboxPackageManager().installPackageAsUser(packageInfo.applicationInfo.sourceDir, InstallOption.installBySystem(), userId);
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
            return new InstallResult().installError(e.getMessage());
        }
    }

    public InstallResult installPackageAsUser(File apk, int userId) {
        
        try {
            PackageInfo packageInfo = getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), 0);
            if (packageInfo != null) {
                String packageName = packageInfo.packageName;
                if (packageName.equals(getHostPkg())) {
                    return new InstallResult().installError("Cannot clone the PCP host app from within the sandbox. This would create infinite recursion and is not allowed for security reasons.");
                }
            }
        } catch (Exception e) {
            
            Slog.w(TAG, "Could not verify package info for APK: " + apk.getAbsolutePath());
        }
        
        return getSandboxPackageManager().installPackageAsUser(apk.getAbsolutePath(), InstallOption.installByStorage(), userId);
    }

    public InstallResult installPackageAsUser(Uri apk, int userId) {
        
        return getSandboxPackageManager().installPackageAsUser(apk.toString(), InstallOption.installByStorage().makeUriFile(), userId);
    }





    public List<ApplicationInfo> getInstalledApplications(int flags, int userId) {
        return getSandboxPackageManager().getInstalledApplications(flags, userId);
    }

    public List<PackageInfo> getInstalledPackages(int flags, int userId) {
        return getSandboxPackageManager().getInstalledPackages(flags, userId);
    }

    public void clearPackage(String packageName, int userId) {
        SandboxPackageManager.get().clearPackage(packageName, userId);
    }

    public void stopPackage(String packageName, int userId) {
        SandboxPackageManager.get().stopPackage(packageName, userId);
    }

    public List<SandboxUserInfo> getUsers() {
        return SandboxUserManager.get().getUsers();
    }

    public SandboxUserInfo createUser(int userId) {
        return SandboxUserManager.get().createUser(userId);
    }

    public void deleteUser(int userId) {
        SandboxUserManager.get().deleteUser(userId);
    }

    public List<AppLifecycleCallback> getAppLifecycleCallbacks() {
        return mAppLifecycleCallbacks;
    }

    public void removeAppLifecycleCallback(AppLifecycleCallback appLifecycleCallback) {
        mAppLifecycleCallbacks.remove(appLifecycleCallback);
    }

    public void addAppLifecycleCallback(AppLifecycleCallback appLifecycleCallback) {
        mAppLifecycleCallbacks.add(appLifecycleCallback);
    }

    public boolean isSupportGms() {
        return GmsCore.isSupportGms();
    }

    public boolean isInstallGms(int userId) {
        return GmsCore.isInstalledGoogleService(userId);
    }

    public boolean hasGmsTraces(int userId) {
        return GmsCore.hasGmsTraces(userId);
    }

    public InstallResult installGms(int userId) {
        return GmsCore.installGApps(userId);
    }

    public boolean uninstallGms(int userId) {
        GmsCore.uninstallGApps(userId);
        return !GmsCore.isInstalledGoogleService(userId);
    }

    public boolean wipeGms(int userId) {
        GmsCore.wipeGApps(userId);
        return !GmsCore.hasGmsTraces(userId);
    }

    
    private enum ProcessType {
        
        Server,
        
        SandboxAppClient,
        
        Main,
    }

    public boolean isSandboxAppProcess() {
        return mProcessType == ProcessType.SandboxAppClient;
    }

    public boolean isMainProcess() {
        return mProcessType == ProcessType.Main;
    }

    public boolean isServerProcess() {
        return mProcessType == ProcessType.Server;
    }

    @Override
    public boolean isHideRoot() {
        return mClientConfiguration.isHideRoot();
    }

    @Override
    public boolean isDisableFlagSecure() {
        return mClientConfiguration.isDisableFlagSecure();
    }



    @Override
    public String getHostPackageName() {
        return mClientConfiguration.getHostPackageName();
    }

    @Override
    public boolean requestInstallPackage(File file, int userId) {
        return mClientConfiguration.requestInstallPackage(file, userId);
    }

    private void startLogcat() {
        new Thread(() -> {
            File logFile = null;
            Context context = getContext();
            String fileName = context.getPackageName() + "_logcat.txt";
            boolean useMediaStore = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
            
            
            logDeviceInfo();
            
            try {
                if (useMediaStore) {
                    
                    android.content.ContentValues values = new android.content.ContentValues();
                    values.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName);
                    values.put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain");
                    values.put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/logs");
                    android.net.Uri uri = context.getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri != null) {
                        try (java.io.OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                            
                            ShellUtils.execCommand("logcat -c", false);
                            java.lang.Process process = Runtime.getRuntime().exec("logcat");
                            try (java.io.InputStream in = process.getInputStream()) {
                                byte[] buffer = new byte[4096];
                                int len;
                                while ((len = in.read(buffer)) != -1) {
                                    out.write(buffer, 0, len);
                                }
                            }
                        }
                    }
                } else {
                    
                    File docuentsdir = new File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "logs");
                    if (!docuentsdir.exists()) {
                        docuentsdir.mkdirs();
                    }
                    logFile = new File(docuentsdir, fileName);
                    FileUtils.deleteDir(logFile);
                    ShellUtils.execCommand("logcat -c", false);
                    ShellUtils.execCommand("logcat -f " + logFile.getAbsolutePath(), false);
                }
            } catch (Exception e) {
                Slog.e(TAG, "Failed to save logcat: " + e.getMessage());
            }
        }).start();
    }

    
    private void logDeviceInfo() {
        try {
            Slog.i(TAG, "╔══════════════════════════════════════════════════════════════╗");
            Slog.i(TAG, "║                    DEVICE INFORMATION                        ║");
            Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
            
            
            Slog.i(TAG, "║ Android Version: " + Build.VERSION.RELEASE);
            Slog.i(TAG, "║ SDK Level: " + Build.VERSION.SDK_INT);
            Slog.i(TAG, "║ Build ID: " + Build.ID);
            Slog.i(TAG, "║ Build Display: " + Build.DISPLAY);
            
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Slog.i(TAG, "║ Security Patch: " + Build.VERSION.SECURITY_PATCH);
            }
            
            
            Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
            Slog.i(TAG, "║ Manufacturer: " + Build.MANUFACTURER);
            Slog.i(TAG, "║ Brand: " + Build.BRAND);
            Slog.i(TAG, "║ Model: " + Build.MODEL);
            Slog.i(TAG, "║ Device: " + Build.DEVICE);
            Slog.i(TAG, "║ Product: " + Build.PRODUCT);
            Slog.i(TAG, "║ Board: " + Build.BOARD);
            Slog.i(TAG, "║ Hardware: " + Build.HARDWARE);
            
            
            Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
            Slog.i(TAG, "║ Supported ABIs: " + String.join(", ", Build.SUPPORTED_ABIS));
            if (Build.SUPPORTED_32_BIT_ABIS.length > 0) {
                Slog.i(TAG, "║ 32-bit ABIs: " + String.join(", ", Build.SUPPORTED_32_BIT_ABIS));
            }
            if (Build.SUPPORTED_64_BIT_ABIS.length > 0) {
                Slog.i(TAG, "║ 64-bit ABIs: " + String.join(", ", Build.SUPPORTED_64_BIT_ABIS));
            }
            
            
            Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
            Slog.i(TAG, "║ Fingerprint: " + Build.FINGERPRINT);
            Slog.i(TAG, "║ Type: " + Build.TYPE);
            Slog.i(TAG, "║ Tags: " + Build.TAGS);
            
            
            try {
                Runtime runtime = Runtime.getRuntime();
                long maxMem = runtime.maxMemory() / (1024 * 1024);
                long totalMem = runtime.totalMemory() / (1024 * 1024);
                long freeMem = runtime.freeMemory() / (1024 * 1024);
                Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
                Slog.i(TAG, "║ Max Heap: " + maxMem + " MB");
                Slog.i(TAG, "║ Total Heap: " + totalMem + " MB");
                Slog.i(TAG, "║ Free Heap: " + freeMem + " MB");
                Slog.i(TAG, "║ Used Heap: " + (totalMem - freeMem) + " MB");
            } catch (Exception e) {
                Slog.w(TAG, "║ Memory info unavailable: " + e.getMessage());
            }
            
            
            try {
                Context context = getContext();
                if (context != null) {
                    Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
                    Slog.i(TAG, "║ Package: " + context.getPackageName());
                    android.content.pm.PackageInfo pInfo = context.getPackageManager()
                            .getPackageInfo(context.getPackageName(), 0);
                    Slog.i(TAG, "║ App Version: " + pInfo.versionName);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Slog.i(TAG, "║ Version Code: " + pInfo.getLongVersionCode());
                    } else {
                        Slog.i(TAG, "║ Version Code: " + pInfo.versionCode);
                    }
                }
            } catch (Exception e) {
                Slog.w(TAG, "║ App info unavailable: " + e.getMessage());
            }
            
            
            Slog.i(TAG, "╠══════════════════════════════════════════════════════════════╣");
            Slog.i(TAG, "║ Timestamp: " + new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", 
                    java.util.Locale.getDefault()).format(new java.util.Date()));
            Slog.i(TAG, "╚══════════════════════════════════════════════════════════════╝");
            
        } catch (Exception e) {
            Slog.e(TAG, "Failed to log device info: " + e.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    private static String getProcessName(Context context) {
        int pid = Process.myPid();
        String processName = null;
        
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                List<ActivityManager.RunningAppProcessInfo> processes = am.getRunningAppProcesses();
                if (processes != null) {
                    for (ActivityManager.RunningAppProcessInfo info : processes) {
                        if (info.pid == pid) {
                            processName = info.processName;
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                Slog.w(TAG, "Failed to get process name using modern API", e);
            }
        }
        
        
        if (processName == null) {
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                List<ActivityManager.RunningAppProcessInfo> processes = am.getRunningAppProcesses();
                if (processes != null) {
                    for (ActivityManager.RunningAppProcessInfo info : processes) {
                        if (info.pid == pid) {
                            processName = info.processName;
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                Slog.w(TAG, "Failed to get process name using deprecated API", e);
            }
        }
        
        if (processName == null) {
            throw new RuntimeException("processName = null");
        }
        return processName;
    }

    public static boolean is64Bit() {
        if (BuildCompat.isM()) {
            return Process.is64Bit();
        } else {
            return Build.CPU_ABI.equals("arm64-v8a");
        }
    }

    private void initNotificationManager() {
        NotificationManager nm = (NotificationManager) SandboxEngine.getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        String CHANNEL_ONE_ID = SandboxEngine.getContext().getPackageName() + ".sandbox_core";
        String CHANNEL_ONE_NAME = "PCP Sandbox";
        if (BuildCompat.isOreo()) {
            NotificationChannel notificationChannel = new NotificationChannel(CHANNEL_ONE_ID,
                    CHANNEL_ONE_NAME, NotificationManager.IMPORTANCE_HIGH);
            notificationChannel.enableLights(true);
            notificationChannel.setLightColor(Color.RED);
            notificationChannel.setShowBadge(true);
            notificationChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(notificationChannel);
        }
    }

    public void onBeforeMainLaunchApk(String packageName,int userid) {
        for (AppLifecycleCallback appLifecycleCallback : SandboxEngine.get().getAppLifecycleCallbacks()) {
            appLifecycleCallback.beforeMainLaunchApk(packageName,userid);
        }
    }
    public void onBeforeMainApplicationAttach(Application app, Context context) {
        for (AppLifecycleCallback appLifecycleCallback : SandboxEngine.get().getAppLifecycleCallbacks()) {
            appLifecycleCallback.beforeMainApplicationAttach(app, context);
        }
    }
    public void onAfterMainApplicationAttach(Application app, Context context) {
        for (AppLifecycleCallback appLifecycleCallback : SandboxEngine.get().getAppLifecycleCallbacks()) {
            appLifecycleCallback.afterMainApplicationAttach(app, context);
        }
    }
    public void onBeforeMainActivityOnCreate(android.app.Activity activity) {
        for (AppLifecycleCallback appLifecycleCallback : SandboxEngine.get().getAppLifecycleCallbacks()) {
            appLifecycleCallback.beforeMainActivityOnCreate(activity);
        }
    }
    public void onAfterMainActivityOnCreate(android.app.Activity activity) {
        for (AppLifecycleCallback appLifecycleCallback : SandboxEngine.get().getAppLifecycleCallbacks()) {
            appLifecycleCallback.afterMainActivityOnCreate(activity);
        }
    }


    public static boolean isThreadInit() {
        try {
            return SandboxActivityThread.isThreadInit();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.isThreadInit() failed, returning false", e);
            return false;
        }
    }

    public static SandboxActivityThread currentActivityThread() {
        try {
            return SandboxActivityThread.currentActivityThread();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.currentActivityThread() failed, returning null", e);
            return null;
        }
    }

    public static com.pcptoolkit.sandbox.entity.AppConfig getAppConfig() {
        try {
            return SandboxActivityThread.getAppConfig();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getAppConfig() failed, returning null", e);
            return null;
        }
    }

    public static String getAppProcessName() {
        try {
            return SandboxActivityThread.getAppProcessName();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getAppProcessName() failed, returning null", e);
            return null;
        }
    }

    public static String getAppPackageName() {
        try {
            return SandboxActivityThread.getAppPackageName();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getAppPackageName() failed, returning null", e);
            return null;
        }
    }

    public static Application getApplication() {
        try {
            return SandboxActivityThread.getApplication();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getApplication() failed, returning null", e);
            return null;
        }
    }

    public static int getAppPid() {
        try {
            return SandboxActivityThread.getAppPid();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getAppPid() failed, returning -1", e);
            return -1;
        }
    }

    public static int getSandboxUid() {
        try {
            return SandboxActivityThread.getSandboxUid();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getSandboxUid() failed, returning -1", e);
            return -1;
        }
    }

    public static int getCallingBUid() {
        try {
            return SandboxActivityThread.getCallingBUid();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getCallingBUid() failed, returning -1", e);
            return -1;
        }
    }

    public static int getUid() {
        try {
            return SandboxActivityThread.getUid();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getUid() failed, returning -1", e);
            return -1;
        }
    }

    public static int getUserId() {
        try {
            return SandboxActivityThread.getUserId();
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.getUserId() failed, returning -1", e);
            return -1;
        }
    }

    public static void ensureActivityContext(android.app.Activity activity) {
        try {
            SandboxActivityThread.ensureActivityContext(activity);
        } catch (Exception e) {
            Slog.w(TAG, "SandboxActivityThread.ensureActivityContext() failed", e);
        }
    }
    
    
    public static void installSystemHooks() {
        try {
            CrashHandler.create();
            ContextWrapperHook.installHook();
        } catch (Exception e) {
            Slog.e(TAG, "Failed to install system hooks", e);
        }
    }
    
    
    private void setEssentialProperties(Context context, ClientConfiguration clientConfiguration, boolean isHostMainProcess) {
        if (clientConfiguration == null) {
            throw new IllegalArgumentException("ClientConfiguration is null!");
        }

        // Avoid loading the native sandbox library in the host main/UI process.
        // On some devices this can destabilize rendering (Surface/GraphicBuffer/EGL).
        if (isHostMainProcess) {
            try {
                Reflection.unseal(context);
            } catch (Throwable t) {
                Slog.w(TAG, "Reflection.unseal failed: " + t.getMessage());
            }
        } else {
            if (!NativeCore.disableHiddenApi()) {
                try {
                    Reflection.unseal(context);
                } catch (Throwable t) {
                    Slog.w(TAG, "Reflection.unseal failed: " + t.getMessage());
                }
            }

            try {
                NativeCore.disableResourceLoading();
            } catch (Exception e) {
                Slog.w(TAG, "Failed to call native resource disabling: " + e.getMessage());
            }
        }
        
        
        try {
            
            System.setProperty("android.view.WindowManager.IGNORE_WINDOW_LEAKS", "true");
            System.setProperty("android.app.Activity.IGNORE_WINDOW_LEAKS", "true");
            System.setProperty("android.view.WindowManager.SUPPRESS_WINDOW_LEAK_WARNINGS", "true");
            
            
            try {
                Class<?> resourcesManagerClass = Class.forName("android.app.ResourcesManager");
                Field disableOverlayField = resourcesManagerClass.getDeclaredField("mDisableOverlayLoading");
                disableOverlayField.setAccessible(true);
                
            } catch (Exception e) {
                Slog.w(TAG, "Could not access ResourcesManager overlay field: " + e.getMessage());
            }
        } catch (Exception e) {
            Slog.w(TAG, "Failed to set essential properties: " + e.getMessage());
        }
    }

    private static void ensureProperInitialization() {
        try {
            // Keep the host main/UI process as “clean” as possible: no native init or
            // ActivityThread hooking. These are intended for virtualized app/server processes
            // and may destabilize rendering on some OEM builds.
            if (SandboxEngine.get().isMainProcess()) {
                Slog.d(TAG, "Main process detected; skipping NativeCore/SandboxActivityThread initialization");
                return;
            }

            
            Slog.d(TAG, "Ensuring proper initialization order...");
            
            
            try {
                NativeCore.init(android.os.Build.VERSION.SDK_INT);
                Slog.d(TAG, "NativeCore initialized successfully");
            } catch (Exception e) {
                Slog.w(TAG, "NativeCore initialization failed: " + e.getMessage());
            }
            
            
            try {
                ServiceManager.initServiceClients();
                Slog.d(TAG, "ServiceManager initialized successfully");
            } catch (Exception e) {
                Slog.w(TAG, "ServiceManager initialization failed: " + e.getMessage());
            }
            
            
            try {
                SandboxActivityThread.hookActivityThread();
                Slog.d(TAG, "SandboxActivityThread hooks initialized successfully");
            } catch (Exception e) {
                Slog.w(TAG, "SandboxActivityThread hooks initialization failed: " + e.getMessage());
            }
            
            Slog.d(TAG, "Proper initialization order ensured");
        } catch (Exception e) {
            Slog.e(TAG, "Failed to ensure proper initialization order", e);
        }
    }

    
    public static boolean isRunningApplication(String packageName, int userId) {
        try {
            return getSandboxActivityManager().queryGameTaskState(packageName, userId)
                    == com.pcptoolkit.sandbox.core.system.am.GameTaskStateCode.RETURNABLE;
        } catch (Exception e) {
            Slog.w(TAG, "isRunningApplication failed: " + e.getMessage());
        }
        return false;
    }

    
    public void addServiceAvailableCallback(Runnable callback) {
        synchronized (mServiceCallbackLock) {
            if (mServicesInitialized) {
                
                callback.run();
            } else {
                mServiceAvailableCallbacks.add(callback);
            }
        }
    }
    
    
    public void removeServiceAvailableCallback(Runnable callback) {
        synchronized (mServiceCallbackLock) {
            mServiceAvailableCallbacks.remove(callback);
        }
    }
    
    
    private void notifyServiceAvailableCallbacks() {
        synchronized (mServiceCallbackLock) {
            if (!mServiceAvailableCallbacks.isEmpty()) {
                Slog.d(TAG, "Notifying " + mServiceAvailableCallbacks.size() + " callbacks that services are available");
                for (Runnable callback : mServiceAvailableCallbacks) {
                    try {
                        callback.run();
                    } catch (Exception e) {
                        Slog.e(TAG, "Error in service available callback", e);
                    }
                }
                mServiceAvailableCallbacks.clear();
            }
        }
    }

    
    public boolean waitForServicesAvailable(long timeoutMs) {
        if (mServicesInitialized) {
            return true;
        }
        
        long startTime = System.currentTimeMillis();
        while (!mServicesInitialized && (System.currentTimeMillis() - startTime) < timeoutMs) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        
        return mServicesInitialized;
    }
    
    
    public boolean isServicesAvailable() {
        return mServicesInitialized;
    }

    
    public boolean isHostApp(File apkFile) {
        try {
            if (apkFile == null || !apkFile.exists()) {
                return false;
            }
            
            PackageInfo packageInfo = getPackageManager().getPackageArchiveInfo(apkFile.getAbsolutePath(), 0);
            if (packageInfo != null) {
                String packageName = packageInfo.packageName;
                return packageName.equals(getHostPkg());
            }
        } catch (Exception e) {
            Slog.w(TAG, "Error checking if APK is the PCP host app: " + e.getMessage());
        }
        return false;
    }
    
    
    public boolean isHostApp(String packageName) {
        if (packageName == null || packageName.isEmpty()) {
            return false;
        }
        return packageName.equals(getHostPkg());
    }
    
    
    private void handleServerServiceStartFailure(int retry, int maxRetries, Exception e) {
        if (retry < maxRetries - 1) {
            Slog.w(TAG, "Server service start failed, will retry. Attempt " + (retry + 1) + " of " + maxRetries);
        } else {
            Slog.e(TAG, "Server service start failed after " + maxRetries + " attempts: " + e.getMessage());
            
            tryAlternativeServerStartupMethods();
        }
    }
    
    
    private void handleServerProcessBadError(int retry, int maxRetries) {
        if (retry < maxRetries - 1) {
            Slog.w(TAG, "Server process is bad, attempting recovery. Attempt " + (retry + 1) + " of " + maxRetries);
            
            
            try {
                
                scheduleServerProcessRecovery(retry, maxRetries);
                
            } catch (Exception e) {
                Slog.w(TAG, "Server process recovery failed: " + e.getMessage());
            }
        } else {
            Slog.e(TAG, "Server process recovery failed after " + maxRetries + " attempts");
            
            tryAlternativeServerStartupMethods();
        }
    }
    
    
    private void scheduleServerProcessRecovery(int retry, int maxRetries) {
        try {
            int delayMs = 2000; 
            Slog.d(TAG, "Scheduling server process recovery in " + delayMs + "ms");
            
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        Slog.d(TAG, "Executing server process recovery");
                        
                        refreshServerProcessContext();
                        
                        
                        if (isServerProcess() && mClientConfiguration.isEnableDaemonService()) {
                            Intent intent = new Intent();
                            intent.setClass(getContext(), DaemonService.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            
                            if (BuildCompat.isOreo()) {
                                getContext().startForegroundService(intent);
                            } else {
                                getContext().startService(intent);
                            }
                        }
                        
                    } catch (Exception e) {
                        Slog.w(TAG, "Server process recovery execution failed: " + e.getMessage());
                    }
                }
            }, delayMs);
            
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule server process recovery: " + e.getMessage());
        }
    }
    
    
    private void tryAlternativeServerStartupMethods() {
        Slog.w(TAG, "Trying alternative startup methods for server process...");
        
        try {
            
            Context alternativeContext = getAlternativeContext();
            if (alternativeContext != null) {
                Intent intent = new Intent();
                intent.setClass(alternativeContext, DaemonService.class);
                alternativeContext.startService(intent);
                Slog.d(TAG, "Alternative context startup successful for server process");
                return;
            }
        } catch (Exception e) {
            Slog.w(TAG, "Alternative context startup failed for server process: " + e.getMessage());
        }
        
        try {
            
            Context appContext = getContext().getApplicationContext();
            if (appContext != null && appContext != getContext()) {
                Intent intent = new Intent();
                intent.setClass(appContext, DaemonService.class);
                appContext.startService(intent);
                Slog.d(TAG, "Application context startup successful for server process");
                return;
            }
        } catch (Exception e) {
            Slog.w(TAG, "Application context startup failed for server process: " + e.getMessage());
        }
        
        Slog.e(TAG, "All alternative startup methods failed for server process");
    }
    
    
    private void refreshServerProcessContext() {
        try {
            
            
            Slog.d(TAG, "Attempting to refresh server process context");
            
            
            
        } catch (Exception e) {
            Slog.w(TAG, "Server process context refresh failed: " + e.getMessage());
        }
    }
    
    
    private void scheduleDelayedServerServiceStart() {
        try {
            
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    Slog.d(TAG, "Executing delayed server service start");
                    if (isServerProcess() && mClientConfiguration.isEnableDaemonService()) {
                        
                        try {
                            Intent intent = new Intent();
                            intent.setClass(getContext(), DaemonService.class);
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            
                            if (BuildCompat.isOreo()) {
                                getContext().startForegroundService(intent);
                            } else {
                                getContext().startService(intent);
                            }
                            Slog.d(TAG, "Delayed server service start successful");
                        } catch (Exception e) {
                            Slog.e(TAG, "Delayed server service start failed: " + e.getMessage());
                        }
                    }
                }
            }, 5000); 
            
            Slog.d(TAG, "Scheduled delayed server service start in 5 seconds");
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule delayed server service start: " + e.getMessage());
        }
    }
    
    
    private void scheduleDelayedServerRetry(Intent intent, int retry) {
        try {
            int delayMs = 1000 * retry;
            Slog.d(TAG, "Scheduling delayed server retry in " + delayMs + "ms");
            
            android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        Slog.d(TAG, "Executing delayed server retry for DaemonService");
                        if (BuildCompat.isOreo()) {
                            getContext().startForegroundService(intent);
                        } else {
                            getContext().startService(intent);
                        }
                        Slog.d(TAG, "Delayed server retry successful");
                    } catch (Exception e) {
                        Slog.e(TAG, "Delayed server retry failed: " + e.getMessage());
                        
                        tryAlternativeServerStartupMethods();
                    }
                }
            }, delayMs);
            
        } catch (Exception e) {
            Slog.w(TAG, "Failed to schedule delayed server retry: " + e.getMessage());
            
            tryAlternativeServerStartupMethods();
        }
    }
}
