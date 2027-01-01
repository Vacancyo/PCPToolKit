package com.pcptoolkit.sandbox.framework.client;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.RemoteException;
import android.util.Log;

import java.io.File;
import java.util.Collections;
import java.util.List;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.core.system.ServiceManager;
import com.pcptoolkit.sandbox.core.system.pm.ISandboxPackageManagerService;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.entity.pm.InstallResult;
import com.pcptoolkit.sandbox.entity.pm.InstalledPackage;
import com.pcptoolkit.sandbox.utils.TransactionThrottler;


public class SandboxPackageManager extends SandboxServiceClient<ISandboxPackageManagerService> {
    private static final SandboxPackageManager INSTANCE = new SandboxPackageManager();
    private final TransactionThrottler transactionThrottler = new TransactionThrottler();

    public static SandboxPackageManager get() {
        return INSTANCE;
    }
    
    
    public void resetTransactionThrottler() {
        transactionThrottler.reset();
    }
    
    
    public void forceReinitialize() {
        Log.d(TAG, "Force reinitializing PackageManager service");
        clearServiceCache();
        resetTransactionThrottler();
        
        
        try {
            ISandboxPackageManagerService service = getService();
            if (service != null) {
                Log.d(TAG, "Successfully reinitialized PackageManager service");
            } else {
                Log.w(TAG, "Failed to reinitialize PackageManager service");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error during service reinitialization", e);
        }
    }

    
    public ISandboxPackageManagerService getServiceWithFallback() {
        ISandboxPackageManagerService service = getService();
        if (service == null) {
            Log.w(TAG, "PackageManager service is null, attempting reinitialization");
            forceReinitialize();
            service = getService();
        }
        return service;
    }

    @Override
    protected String getServiceName() {
        return ServiceManager.PACKAGE_MANAGER;
    }

    public Intent getLaunchIntentForPackage(String packageName, int userId) {
        
        Intent intentToResolve = new Intent(Intent.ACTION_MAIN);
        intentToResolve.addCategory(Intent.CATEGORY_INFO);
        intentToResolve.setPackage(packageName);
        List<ResolveInfo> ris = queryLaunchActivities(intentToResolve,
                0,
                intentToResolve.resolveTypeIfNeeded(SandboxEngine.getContext().getContentResolver()),
                userId);

        
        if (ris == null || ris.size() <= 0) {
            
            intentToResolve.removeCategory(Intent.CATEGORY_INFO);
            intentToResolve.addCategory(Intent.CATEGORY_LAUNCHER);
            intentToResolve.setPackage(packageName);
            ris = queryLaunchActivities(intentToResolve,
                    0,
                    intentToResolve.resolveTypeIfNeeded(SandboxEngine.getContext().getContentResolver()),
                    userId);
        }
        if (ris == null || ris.size() <= 0) {
            return null;
        }
        Intent intent = new Intent(intentToResolve);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.setClassName(ris.get(0).activityInfo.packageName,
                ris.get(0).activityInfo.name);
        return intent;
    }
    
    
    private List<ResolveInfo> queryLaunchActivities(Intent intent, int flags, String type, int userId) {
        return readStrict(service -> service.queryIntentActivities(intent, flags, type, userId));
    }

    @FunctionalInterface
    private interface Query<T> {
        T run(ISandboxPackageManagerService service) throws RemoteException;
    }

    // Reads are safe to retry once after a dead Binder. Never invent metadata
    // or infer installation state from the host package manager.
    private <T> T readStrict(Query<T> query) {
        for (int attempt = 0; attempt < 2; attempt++) {
            ISandboxPackageManagerService service = getService();
            if (service == null) throw new IllegalStateException("Sandbox package manager unavailable");
            try {
                T value = query.run(service);
                transactionThrottler.reset();
                return value;
            } catch (android.os.DeadObjectException dead) {
                clearDeadServiceCache();
                if (attempt == 1) throw new IllegalStateException("Sandbox package manager died", dead);
            } catch (RemoteException error) {
                throw new IllegalStateException("Sandbox package query failed", error);
            }
        }
        throw new IllegalStateException("Sandbox package manager unavailable");
    }

    public ResolveInfo resolveService(Intent intent, int flags, String resolvedType, int userId) {
        
        if (transactionThrottler.shouldThrottle()) {
            Log.w(TAG, "Throttling resolveService due to recent failures");
            return null;
        }
        
        try {
            ISandboxPackageManagerService service = getService();
            if (service != null) {
                ResolveInfo result = service.resolveService(intent, flags, resolvedType, userId);
                
                transactionThrottler.reset();
                return result;
            } else {
                Log.w(TAG, "PackageManager service is null, returning null for resolveService");
            }
        } catch (android.os.DeadObjectException e) {
            Log.w(TAG, "PackageManager service died during resolveService, clearing service and retrying", e);
            transactionThrottler.recordFailure();
            
            clearServiceCache();
            
            try {
                ISandboxPackageManagerService service = getService();
                if (service != null) {
                    ResolveInfo result = service.resolveService(intent, flags, resolvedType, userId);
                    transactionThrottler.reset(); 
                    return result;
                }
            } catch (Exception retryException) {
                Log.e(TAG, "Retry failed for resolveService", retryException);
                transactionThrottler.recordFailure();
            }
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in resolveService", e);
            transactionThrottler.recordFailure();
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error in resolveService", e);
            transactionThrottler.recordFailure();
        }
        return null;
    }

    public ResolveInfo resolveActivity(Intent intent, int flags, String resolvedType, int userId) {
        
        if (transactionThrottler.shouldThrottle()) {
            Log.w(TAG, "Throttling resolveActivity due to recent failures");
            return null;
        }
        
        try {
            ISandboxPackageManagerService service = getService();
            if (service != null) {
                ResolveInfo result = service.resolveActivity(intent, flags, resolvedType, userId);
                
                transactionThrottler.reset();
                return result;
            } else {
                Log.w(TAG, "PackageManager service is null, returning null for resolveActivity");
            }
        } catch (android.os.DeadObjectException e) {
            Log.w(TAG, "PackageManager service died during resolveActivity, clearing service and retrying", e);
            transactionThrottler.recordFailure();
            
            clearServiceCache();
            
            try {
                ISandboxPackageManagerService service = getService();
                if (service != null) {
                    ResolveInfo result = service.resolveActivity(intent, flags, resolvedType, userId);
                    transactionThrottler.reset(); 
                    return result;
                }
            } catch (Exception retryException) {
                Log.e(TAG, "Retry failed for resolveActivity", retryException);
                transactionThrottler.recordFailure();
            }
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in resolveActivity", e);
            transactionThrottler.recordFailure();
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error in resolveActivity", e);
            transactionThrottler.recordFailure();
        }
        return null;
    }

    public ProviderInfo resolveContentProvider(String authority, int flags, int userId) {
        
        if (transactionThrottler.shouldThrottle()) {
            Log.w(TAG, "Throttling resolveContentProvider due to recent failures");
            return null;
        }
        
        try {
            ISandboxPackageManagerService service = getService();
            if (service != null) {
                ProviderInfo result = service.resolveContentProvider(authority, flags, userId);
                
                transactionThrottler.reset();
                return result;
            } else {
                Log.w(TAG, "PackageManager service is null, returning null for resolveContentProvider");
            }
        } catch (android.os.DeadObjectException e) {
            Log.w(TAG, "PackageManager service died during resolveContentProvider, clearing service and retrying", e);
            transactionThrottler.recordFailure();
            
            clearServiceCache();
            
            try {
                ISandboxPackageManagerService service = getService();
                if (service != null) {
                    ProviderInfo result = service.resolveContentProvider(authority, flags, userId);
                    transactionThrottler.reset(); 
                    return result;
                }
            } catch (Exception retryException) {
                Log.e(TAG, "Retry failed for resolveContentProvider", retryException);
                transactionThrottler.recordFailure();
            }
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in resolveContentProvider", e);
            transactionThrottler.recordFailure();
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error in resolveContentProvider", e);
            transactionThrottler.recordFailure();
        }
        return null;
    }

    public ResolveInfo resolveIntent(Intent intent, String resolvedType, int flags, int userId) {
        try {
            return getService().resolveIntent(intent, resolvedType, flags, userId);
        } catch (RemoteException e) {
            crash(e);
        }
        return null;
    }

    public ApplicationInfo getApplicationInfo(String packageName, int flags, int userId) {
        try {
            return readStrict(service -> service.getApplicationInfo(packageName, flags, userId));
        } catch (IllegalStateException error) {
            Log.w(TAG, "Application metadata unavailable for " + packageName, error);
            return null;
        }
    }

    public PackageInfo getPackageInfoStrict(String packageName, int flags, int userId) {
        return readStrict(service -> service.getPackageInfo(packageName, flags, userId));
    }

    public PackageInfo getPackageInfo(String packageName, int flags, int userId) {
        try {
            return getPackageInfoStrict(packageName, flags, userId);
        } catch (IllegalStateException error) {
            Log.w(TAG, "Package metadata unavailable for " + packageName, error);
            return null;
        }
    }

    public ActivityInfo getReceiverInfo(ComponentName component, int flags, int userId) {
        try {
            return readStrict(service -> service.getReceiverInfo(component, flags, userId));
        } catch (IllegalStateException error) {
            Log.w(TAG, "Receiver metadata unavailable for " + component, error);
            return null;
        }
    }

    public ServiceInfo getServiceInfo(ComponentName component, int flags, int userId) {
        try {
            return readStrict(service -> service.getServiceInfo(component, flags, userId));
        } catch (IllegalStateException error) {
            Log.w(TAG, "Service metadata unavailable for " + component, error);
            return null;
        }
    }

    public ActivityInfo getActivityInfo(ComponentName component, int flags, int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            if (service == null) {
                Log.w(TAG, "PackageManager service is null for getActivityInfo, returning null");
                return null;
            }
            return service.getActivityInfo(component, flags, userId);
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in getActivityInfo for " + component, e);
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Exception in getActivityInfo for " + component, e);
            return null;
        }
    }

    public ProviderInfo getProviderInfo(ComponentName component, int flags, int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            if (service == null) {
                Log.w(TAG, "PackageManager service is null for getProviderInfo, returning null");
                return null;
            }
            return service.getProviderInfo(component, flags, userId);
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in getProviderInfo for " + component, e);
            return null;
        } catch (Exception e) {
            Log.e(TAG, "Exception in getProviderInfo for " + component, e);
            return null;
        }
    }

    public List<ResolveInfo> queryIntentActivities(Intent intent, int flags, String resolvedType, int userId) {
        try {
            List<ResolveInfo> result = readStrict(service -> service.queryIntentActivities(intent, flags, resolvedType, userId));
            return result == null ? Collections.emptyList() : result;
        } catch (IllegalStateException error) {
            Log.w(TAG, "Activity query unavailable", error);
            return Collections.emptyList();
        }
    }

    public List<ResolveInfo> queryBroadcastReceivers(Intent intent, int flags, String resolvedType, int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            if (service != null) {
                return service.queryBroadcastReceivers(intent, flags, resolvedType, userId);
            } else {
                Log.w(TAG, "PackageManager service is null, returning empty list for queryBroadcastReceivers");
                return Collections.emptyList();
            }
        } catch (android.os.DeadObjectException e) {
            Log.w(TAG, "PackageManager service died during queryBroadcastReceivers, clearing cache and retrying", e);
            clearServiceCache(); 
            try {
                
                ISandboxPackageManagerService service = getService();
                if (service != null) {
                    return service.queryBroadcastReceivers(intent, flags, resolvedType, userId);
                }
            } catch (Exception retryException) {
                Log.e(TAG, "Retry failed for queryBroadcastReceivers", retryException);
            }
            return Collections.emptyList();
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in queryBroadcastReceivers", e);
            crash(e);
        }
        return Collections.emptyList();
    }

    public List<ProviderInfo> queryContentProviders(String processName, int uid, int flags, int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            if (service != null) {
                return service.queryContentProviders(processName, uid, flags, userId);
            } else {
                Log.w(TAG, "PackageManager service is null, returning empty list for queryContentProviders");
                return Collections.emptyList();
            }
        } catch (android.os.DeadObjectException e) {
            Log.w(TAG, "PackageManager service died during queryContentProviders, clearing cache and retrying", e);
            clearServiceCache(); 
            try {
                
                ISandboxPackageManagerService service = getService();
                if (service != null) {
                    return service.queryContentProviders(processName, uid, flags, userId);
                }
            } catch (Exception retryException) {
                Log.e(TAG, "Retry failed for queryContentProviders", retryException);
            }
            return Collections.emptyList();
        } catch (RemoteException e) {
            Log.e(TAG, "RemoteException in queryContentProviders", e);
            crash(e);
        }
        return Collections.emptyList();
    }

    public InstallResult installPackageAsUser(String file, InstallOption option, int userId) {
        try {
            
            if (file != null && !file.isEmpty()) {
                try {
                    
                    Uri uri = Uri.parse(file);
                    String scheme = uri.getScheme();
                    boolean looksLikeUri = scheme != null && !scheme.isEmpty();

                    // Only run archive precheck for real filesystem paths.
                    // On Android, passing a content:// URI to getPackageArchiveInfo() produces a broken
                    // "/content:/..." path and noisy zip/apk parse failures.
                    if (!looksLikeUri && !file.startsWith("/content:/") && !file.startsWith("content:/")) {
                        PackageInfo packageInfo = SandboxEngine.getPackageManager().getPackageArchiveInfo(file, 0);
                        if (packageInfo != null) {
                            String packageName = packageInfo.packageName;
                            String hostPackageName = SandboxEngine.getHostPkg();
                            if (packageName.equals(hostPackageName)) {
                                Log.w(TAG, "Attempt to install PCP host app detected and blocked: " + packageName);
                                return new InstallResult().installError("Cannot clone the PCP host app from within the sandbox. This would create infinite recursion and is not allowed for security reasons.");
                            }
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Could not verify package info for: " + file, e);
                }
            }
            
            ISandboxPackageManagerService service = getServiceWithFallback();
            if (service == null) {
                Log.w(TAG, "PackageManager service is null in installPackageAsUser, returning install error");
                return new InstallResult().installError("PackageManager service unavailable");
            }
            return service.installPackageAsUser(file, option, userId);
        } catch (RemoteException e) {
            crash(e);
        }
        return new InstallResult().installError("Remote exception during install");
    }

    public List<ApplicationInfo> getInstalledApplications(int flags, int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            return service == null ? Collections.emptyList() : service.getInstalledApplications(flags, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return Collections.emptyList();
    }

    public List<PackageInfo> getInstalledPackages(int flags, int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            return service == null ? Collections.emptyList() : service.getInstalledPackages(flags, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return Collections.emptyList();
    }

    public void clearPackage(String packageName, int userId) {
        try {
            getService().clearPackage(packageName, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void stopPackage(String packageName, int userId) {
        try {
            getService().stopPackage(packageName, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void uninstallPackageAsUser(String packageName, int userId) {
        try {
            getService().uninstallPackageAsUser(packageName, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public void uninstallPackage(String packageName) {
        try {
            getService().uninstallPackage(packageName);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public boolean isInstalledStrict(String packageName, int userId) {
        return readStrict(service -> service.isInstalled(packageName, userId));
    }

    public boolean isInstalled(String packageName, int userId) {
        try {
            return isInstalledStrict(packageName, userId);
        } catch (IllegalStateException error) {
            Log.w(TAG, "Installation state unavailable for " + packageName, error);
            return false;
        }
    }

    public List<InstalledPackage> getInstalledPackagesAsUser(int userId) {
        try {
            ISandboxPackageManagerService service = getService();
            return service == null ? Collections.emptyList() : service.getInstalledPackagesAsUser(userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return Collections.emptyList();
    }

    public String[] getPackagesForUid(int uid) {
        try {
            ISandboxPackageManagerService service = getService();
            return service == null ? new String[]{} : service.getPackagesForUid(uid, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return new String[]{};
    }

    private void crash(Throwable e) {
        e.printStackTrace();
    }

}
