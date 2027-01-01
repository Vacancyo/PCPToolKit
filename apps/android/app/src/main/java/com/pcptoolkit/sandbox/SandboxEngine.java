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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.Map;


import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThread;
import me.weishu.reflection.Reflection;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.app.LauncherActivity;
import com.pcptoolkit.sandbox.app.configuration.AppLifecycleCallback;
import com.pcptoolkit.sandbox.app.configuration.ClientConfiguration;
import com.pcptoolkit.sandbox.core.GMSCore;
import com.pcptoolkit.sandbox.core.NativeCore;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.DaemonService;
import com.pcptoolkit.sandbox.core.system.ServiceManager;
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

    private static final SandboxEngine INSTANCE = new SandboxEngine();
    private static Context context;
    
    
    static {
        installSystemHooks();
    }

    private ProcessType processType;
    private final Map<String, IBinder> services = new ConcurrentHashMap<>();
    private Thread.UncaughtExceptionHandler exceptionHandler;
    private ClientConfiguration clientConfiguration;
    private final List<AppLifecycleCallback> appLifecycleCallbacks = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int hostUid = Process.myUid();
    private final int hostUserId = hostUid / ANDROID_UID_PER_USER_RANGE;

    private static final int MAX_DAEMON_ATTEMPTS = 3;
    private final java.util.concurrent.atomic.AtomicBoolean daemonStartQueued =
            new java.util.concurrent.atomic.AtomicBoolean();

    private int currentAppUid = -1;
    private String currentAppPackage = null;
    private boolean isSandboxedEnvironment = false;
    private String processName;

    public static SandboxEngine get() {
        return INSTANCE;
    }

    public Handler getHandler() {
        return handler;
    }

    public static PackageManager getPackageManager() {
        return context.getPackageManager();
    }

    public static String getHostPkg() {
        return get().getHostPackageName();
    }

    public static int getHostUid() {
        return get().hostUid;
    }

    public static int getHostUserId() {
        return get().hostUserId;
    }

    public static Context getContext() {
        return context;
    }

    public Thread.UncaughtExceptionHandler getExceptionHandler() {
        return exceptionHandler;
    }

    public void setExceptionHandler(Thread.UncaughtExceptionHandler exceptionHandler) {
        this.exceptionHandler = exceptionHandler;
    }

    
    public void setCurrentAppUid(int uid, String packageName) {
        currentAppUid = uid;
        currentAppPackage = packageName;
        
        
        if (uid != hostUid && uid > Process.FIRST_APPLICATION_UID && uid < Process.LAST_APPLICATION_UID) {
            isSandboxedEnvironment = true;
            Slog.d("SandboxEngine", "Detected sandboxed environment for " + packageName + " with UID: " + uid);
        }
    }

    public int getCurrentAppUid() {
        return currentAppUid > 0 ? currentAppUid : hostUid;
    }

    public String getCurrentAppPackage() {
        return currentAppPackage != null ? currentAppPackage : getHostPackageName();
    }

    public boolean isSandboxedEnvironment() {
        return isSandboxedEnvironment;
    }

    
    public int resolveUidForOperation(int originalUid, String operation) {
        try {
            
            if (originalUid > 0 && originalUid < Process.FIRST_APPLICATION_UID) {
                return originalUid;
            }
            
            
            if (originalUid > Process.LAST_APPLICATION_UID) {
                return originalUid;
            }

            
            if (isSandboxedEnvironment && currentAppUid > 0) {
                Slog.d("SandboxEngine", "Resolving UID for " + operation + ": " + originalUid + " -> " + currentAppUid);
                return currentAppUid;
            }

            
            return originalUid;
        } catch (Exception e) {
            Slog.e("SandboxEngine", "Error resolving UID for " + operation + ": " + e.getMessage());
            return originalUid;
        }
    }

    /** Acquire only the requested service; Provider replies must contain a live Binder. */
    public IBinder getService(String name) {
        IBinder cached = services.get(name);
        if (cached != null && cached.isBinderAlive()) {
            return cached;
        }
        if (cached != null) {
            services.remove(name, cached);
        }
        try {
            Bundle request = new Bundle();
            request.putString("_B_|_server_name_", name);
            Bundle result = ProviderCall.callSafely(ProxyManifest.getBindProvider(), "VM", null, request);
            IBinder binder = result == null ? null : BundleCompat.getBinder(result, "_B_|_server_");
            if (binder == null || !binder.isBinderAlive()) {
                if (isMainProcess()) requestDaemonStart();
                return null;
            }
            // A concurrent lookup may already have stored a newer, live connection.
            return services.compute(name, (key, existing) ->
                    existing != null && existing.isBinderAlive() ? existing : binder);
        } catch (Exception e) {
            Slog.w(TAG, "Unable to acquire sandbox service: " + name, e);
            if (isMainProcess()) requestDaemonStart();
            return null;
        }
    }

    /** Daemon lifetime is distinct from Provider/service readiness. Avoid parallel retry chains. */
    private void requestDaemonStart() {
        if ((!isMainProcess() && !isServerProcess())
                || clientConfiguration == null || !clientConfiguration.isEnableDaemonService()) return;
        if (daemonStartQueued.compareAndSet(false, true)) {
            handler.post(() -> startDaemonAttempt(1));
        }
    }

    private void startDaemonAttempt(int attempt) {
        try {
            Intent intent = new Intent(getContext(), DaemonService.class);
            if (BuildCompat.isOreo()) {
                getContext().startForegroundService(intent);
            } else {
                getContext().startService(intent);
            }
            daemonStartQueued.set(false);
        } catch (Exception e) {
            Slog.w(TAG, "Sandbox daemon start failed (attempt " + attempt + ")", e);
            if (attempt < MAX_DAEMON_ATTEMPTS) {
                handler.postDelayed(() -> startDaemonAttempt(attempt + 1), 1000L * attempt);
            } else {
                daemonStartQueued.set(false);
            }
        }
    }

    public void doAttachBaseContext(Context context,
                                   ClientConfiguration clientConfiguration) {
        SandboxEngine.context = context;
        this.clientConfiguration = clientConfiguration;

        final String processName = getProcessName(context);
        this.processName = processName;
        if (processName.equals(SandboxEngine.getHostPkg())) {
            processType = ProcessType.MAIN;
        } else if (processName.endsWith(getContext().getString(R.string.sandbox_service_process))) {
            processType = ProcessType.SERVER;
        } else {
            processType = ProcessType.SANDBOX_APP_CLIENT;
        }

        Slog.i(TAG, "Process detected: name=" + processName + ", hostPkg=" + SandboxEngine.getHostPkg() + ", type=" + processType);

        try {
            setEssentialProperties(context, clientConfiguration, processType == ProcessType.MAIN);

            if (processType == ProcessType.MAIN) {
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
        }
        // Keep the existing server-process behavior: daemon-enabled servers did
        // not enter the app proxy registration path during attach.
        if (!isServerProcess() || !clientConfiguration.isEnableDaemonService()) {
            HookManager.get().init();
        }
    }

    public void doCreate() {
        installSystemHooks();
        long startTime = android.os.SystemClock.elapsedRealtime();
        try {
            if (isMainProcess() || isServerProcess()) requestDaemonStart();
            ensureProperInitialization();
            if (isSandboxAppProcess()) {
                ContentProviderDelegate.init();
            }
            if (!isServerProcess()) getSandboxPackageManager().resetTransactionThrottler();
            // Host service clients are acquired lazily on demand. Do not synchronously
            // probe all providers from Application.onCreate on the UI thread.
            Slog.d(TAG, "PCP Sandbox initialization completed in "
                    + (android.os.SystemClock.elapsedRealtime() - startTime) + "ms");
        } catch (Exception e) {
            Slog.e(TAG, "PCP Sandbox initialization failed", e);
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
        if (clientConfiguration.isEnableLauncherActivity()) {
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
        return StoragePermissionHelper.hasStoragePermission(context);
    }
    
    
    public boolean hasAllFilesAccess() {
        return StoragePermissionHelper.hasAllFilesAccess();
    }
    
    
    public boolean hasFullFileAccess() {
        return StoragePermissionHelper.hasFullFileAccess(context);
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
                
                for (AppLifecycleCallback callback : appLifecycleCallbacks) {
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
        return appLifecycleCallbacks;
    }

    public void removeAppLifecycleCallback(AppLifecycleCallback appLifecycleCallback) {
        appLifecycleCallbacks.remove(appLifecycleCallback);
    }

    public void addAppLifecycleCallback(AppLifecycleCallback appLifecycleCallback) {
        appLifecycleCallbacks.add(appLifecycleCallback);
    }

    public boolean isSupportGms() {
        return GMSCore.isSupportGms();
    }

    public boolean isInstallGms(int userId) {
        return GMSCore.isInstalledGoogleService(userId);
    }

    public boolean hasGmsTraces(int userId) {
        return GMSCore.hasGmsTraces(userId);
    }

    public InstallResult installGms(int userId) {
        return GMSCore.installGApps(userId);
    }

    public boolean uninstallGms(int userId) {
        GMSCore.uninstallGApps(userId);
        return !GMSCore.isInstalledGoogleService(userId);
    }

    public boolean wipeGms(int userId) {
        GMSCore.wipeGApps(userId);
        return !GMSCore.hasGmsTraces(userId);
    }

    
    private enum ProcessType {
        
        SERVER,
        
        SANDBOX_APP_CLIENT,
        
        MAIN,
    }

    public boolean isSandboxAppProcess() {
        return processType == ProcessType.SANDBOX_APP_CLIENT;
    }

    public boolean isMainProcess() {
        return processType == ProcessType.MAIN;
    }

    public boolean isServerProcess() {
        return processType == ProcessType.SERVER;
    }

    @Override
    public boolean isHideRoot() {
        return clientConfiguration.isHideRoot();
    }

    @Override
    public boolean isDisableFlagSecure() {
        return clientConfiguration.isDisableFlagSecure();
    }



    @Override
    public String getHostPackageName() {
        return clientConfiguration.getHostPackageName();
    }

    @Override
    public boolean requestInstallPackage(File file, int userId) {
        return clientConfiguration.requestInstallPackage(file, userId);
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
                if (SandboxEngine.get().isSandboxAppProcess()) ServiceManager.initServiceClients();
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
    
    
}
