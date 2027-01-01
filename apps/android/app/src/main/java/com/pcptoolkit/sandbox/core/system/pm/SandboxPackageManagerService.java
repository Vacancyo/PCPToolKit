package com.pcptoolkit.sandbox.core.system.pm;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.RemoteException;
import android.provider.OpenableColumns;
import android.text.TextUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.GMSCore;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.SandboxProcessManagerService;
import com.pcptoolkit.sandbox.core.system.ISystemService;
import com.pcptoolkit.sandbox.core.system.ProcessRecord;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserInfo;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserManagerService;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.entity.pm.InstallResult;
import com.pcptoolkit.sandbox.entity.pm.InstalledPackage;
import com.pcptoolkit.sandbox.utils.ABIUtils;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.PackageParserCompat;


import static android.content.pm.PackageManager.MATCH_DIRECT_BOOT_UNAWARE;



public class SandboxPackageManagerService extends ISandboxPackageManagerService.Stub implements ISystemService {
    public static final String TAG = "SandboxPackageManagerService";
    public static SandboxPackageManagerService service = new SandboxPackageManagerService();
    private final Settings settings = new Settings();
    private final ComponentResolver componentResolver;
    private static final SandboxUserManagerService userManager = SandboxUserManagerService.get();
    private final List<PackageMonitor> packageMonitors = new CopyOnWriteArrayList<>();

    final Map<String, SandboxPackageSettings> packages = settings.packages;
    // Mutations acquire mInstallLock before mPackages; process callbacks never run under mPackages.
    private final Object installLock = new Object();
    private volatile String mutatingPackage;
    private static final String INSTALL_INPUT_PREFIX = "install-input-";

    public boolean isPackageMutating(String packageName) {
        return packageName != null && packageName.equals(mutatingPackage);
    }

    public static SandboxPackageManagerService get() {
        return service;
    }

    public SandboxPackageManagerService() {
        componentResolver = new ComponentResolver();
        IntentFilter filter = new IntentFilter();
        filter.addAction("android.intent.action.PACKAGE_ADDED");
        filter.addAction("android.intent.action.PACKAGE_REMOVED");
        filter.addDataScheme("package");
        SandboxEngine.getContext()
                .registerReceiver(packageChangedHandler, filter);
    }

    private final BroadcastReceiver packageChangedHandler = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (!TextUtils.isEmpty(action)) {
                if ("android.intent.action.PACKAGE_ADDED".equals(action) || "android.intent.action.PACKAGE_REMOVED".equals(action)) {
                    if ("android.intent.action.PACKAGE_REMOVED".equals(action)
                            && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return;
                    if (intent.getData() != null) refreshHostPackage(intent.getData().getSchemeSpecificPart());
                }
            }
        }
    };

    @Override
    public ApplicationInfo getApplicationInfo(String packageName, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        if (Objects.equals(packageName, SandboxEngine.getHostPkg())) {
            try {
                return SandboxEngine.getPackageManager().getApplicationInfo(packageName, flags);
            } catch (PackageManager.NameNotFoundException e) {
                e.printStackTrace();
            }
            return null;
        }
        flags = updateFlags(flags, userId);
        
        synchronized (packages) {
            
            SandboxPackageSettings ps = findPackage(packageName);
            if (ps != null) {
                SandboxPackage p = ps.pkg;
                return PackageManagerCompat.generateApplicationInfo(p, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public ResolveInfo resolveService(Intent intent, int flags, String resolvedType, int userId) {
        if (!userManager.exists(userId)) return null;
        List<ResolveInfo> query = queryIntentServicesInternal(
                intent, resolvedType, flags, userId);
        if (query != null) {
            if (query.size() >= 1) {
                
                
                return query.get(0);
            }
        }
        return null;
    }

    private List<ResolveInfo> queryIntentServicesInternal(Intent intent, String resolvedType, int flags, int userId) {
        ComponentName comp = intent.getComponent();
        if (comp == null) {
            if (intent.getSelector() != null) {
                intent = intent.getSelector();
                comp = intent.getComponent();
            }
        }
        if (comp != null) {
            final List<ResolveInfo> list = new ArrayList<>(1);
            final ServiceInfo si = getServiceInfo(comp, flags, userId);
            if (si != null) {
                
                
                
                
                final ResolveInfo ri = new ResolveInfo();
                ri.serviceInfo = si;
                list.add(ri);
            }
            return list;
        }

        
        synchronized (packages) {
            String pkgName = intent.getPackage();
            if (pkgName != null) {
                SandboxPackageSettings bPackageSettings = findPackage(pkgName);
                if (bPackageSettings != null) {
                    final SandboxPackage pkg = bPackageSettings.pkg;
                    return componentResolver.queryServices(intent, resolvedType, flags, pkg.services,
                            userId);
                }
            } else {
               return componentResolver.queryServices(intent, resolvedType, flags, userId);
            }
            return Collections.emptyList();
        }
    }

    @Override
    public ResolveInfo resolveActivity(Intent intent, int flags, String resolvedType, int userId) {
        if (!userManager.exists(userId)) return null;
        List<ResolveInfo> resolves = queryIntentActivities(intent, resolvedType, flags, userId);
        return chooseBestActivity(intent, resolvedType, flags, resolves);
    }

    @Override
    public ProviderInfo resolveContentProvider(String authority, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        synchronized (packages) {
            return componentResolver.queryProvider(authority, flags, userId);
        }
    }

    @Override
    public ResolveInfo resolveIntent(Intent intent, String resolvedType, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        List<ResolveInfo> resolves = queryIntentActivities(intent, resolvedType, flags, userId);
        return chooseBestActivity(intent, resolvedType, flags, resolves);
    }

    private ResolveInfo chooseBestActivity(Intent intent, String resolvedType,
                                           int flags, List<ResolveInfo> query) {
        if (query != null) {
            final int N = query.size();
            if (N == 1) {
                return query.get(0);
            } else if (N > 1) {
                
                
                ResolveInfo r0 = query.get(0);
                ResolveInfo r1 = query.get(1);
                
                
                if (r0.priority != r1.priority
                        || r0.preferredOrder != r1.preferredOrder
                        || r0.isDefault != r1.isDefault) {
                    return query.get(0);
                }
            }
        }
        return null;
    }

    private List<ResolveInfo> queryIntentActivities(Intent intent,
                                                    String resolvedType, int flags, int userId) {
        ComponentName comp = intent.getComponent();
        if (comp == null) {
            if (intent.getSelector() != null) {
                intent = intent.getSelector();
                comp = intent.getComponent();
            }
        }

        if (comp != null) {
            final List<ResolveInfo> list = new ArrayList<>(1);
            final ActivityInfo ai = getActivity(comp, flags, userId);
            if (ai != null) {
                
                
                
                
                final ResolveInfo ri = new ResolveInfo();
                ri.activityInfo = ai;
                list.add(ri);
                return list;
            }
        }

        
        synchronized (packages) {
            return componentResolver.queryActivities(intent, resolvedType, flags, userId);
        }
    }

    @Override
    public List<ResolveInfo> queryIntentServices(
            Intent intent, int flags, int userId) {
        final String resolvedType = intent.resolveTypeIfNeeded(SandboxEngine.getContext().getContentResolver());
        return this.queryIntentServicesInternal(intent, resolvedType, flags, userId);
    }

    private ActivityInfo getActivity(ComponentName component, int flags,
                                     int userId) {
        flags = updateFlags(flags, userId);
        synchronized (packages) {
            SandboxPackage.Activity a = componentResolver.getActivity(component);

            if (a != null) {
                SandboxPackageSettings ps = findPackage(component.getPackageName());
                if (ps == null) return null;
                return PackageManagerCompat.generateActivityInfo(a, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public PackageInfo getPackageInfo(String packageName, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        if (Objects.equals(packageName, SandboxEngine.getHostPkg())) {
            try {
                return SandboxEngine.getPackageManager().getPackageInfo(packageName, flags);
            } catch (PackageManager.NameNotFoundException e) {
                e.printStackTrace();
            }
            return null;
        }

        flags = updateFlags(flags, userId);
        SandboxPackageSettings ps = null;
        
        synchronized (packages) {
            
            ps = findPackage(packageName);
            if (ps != null) {
                return PackageManagerCompat.generatePackageInfo(ps, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public ServiceInfo getServiceInfo(ComponentName component, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        synchronized (packages) {
            SandboxPackage.Service s = componentResolver.getService(component);
            if (s != null) {
                SandboxPackageSettings ps = findPackage(component.getPackageName());
                if (ps == null) return null;
                return PackageManagerCompat.generateServiceInfo(
                        s, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public ActivityInfo getReceiverInfo(ComponentName component, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        synchronized (packages) {
            SandboxPackage.Activity a = componentResolver.getReceiver(component);
            if (a != null) {
                SandboxPackageSettings ps = findPackage(component.getPackageName());
                if (ps == null) return null;
                return PackageManagerCompat.generateActivityInfo(
                        a, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public ActivityInfo getActivityInfo(ComponentName component, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        synchronized (packages) {
            SandboxPackage.Activity a = componentResolver.getActivity(component);

            if (a != null) {
                SandboxPackageSettings ps = findPackage(component.getPackageName());
                if (ps == null) return null;
                return PackageManagerCompat.generateActivityInfo(
                        a, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public ProviderInfo getProviderInfo(ComponentName component, int flags, int userId) {
        if (!userManager.exists(userId)) return null;
        synchronized (packages) {
            SandboxPackage.Provider p = componentResolver.getProvider(component);
            if (p != null) {
                SandboxPackageSettings ps = findPackage(component.getPackageName());
                if (ps == null) return null;
                return PackageManagerCompat.generateProviderInfo(
                        p, flags, ps.readUserState(userId), userId);
            }
        }
        return null;
    }

    @Override
    public List<ApplicationInfo> getInstalledApplications(int flags, int userId) {
        return getInstalledApplicationsListInternal(flags, userId, Binder.getCallingUid());
    }

    @Override
    public List<PackageInfo> getInstalledPackages(int flags, int userId) {
        final int callingUid = Binder.getCallingUid();



        if (!userManager.exists(userId)) return Collections.emptyList();

        
        synchronized (packages) {
            ArrayList<PackageInfo> list;
            list = new ArrayList<>(packages.size());
            for (SandboxPackageSettings ps : packages.values()) {






                PackageInfo pi = getPackageInfo(ps.pkg.packageName, flags, userId);
                if (pi != null) {
                    list.add(pi);
                }
            }
            return new ArrayList<>(list);
        }
    }

    private List<ApplicationInfo> getInstalledApplicationsListInternal(int flags, int userId,
                                                                       int callingUid) {
        if (!userManager.exists(userId)) return Collections.emptyList();

        
        synchronized (packages) {
            ArrayList<ApplicationInfo> list;
            list = new ArrayList<>(packages.size());
            Collection<SandboxPackageSettings> packageSettings = packages.values();
            for (SandboxPackageSettings ps : packageSettings) {








                ApplicationInfo ai = PackageManagerCompat.generateApplicationInfo(ps.pkg, flags,
                        ps.readUserState(userId), userId);
                if (ai != null) {
                    list.add(ai);
                }
            }
            return list;
        }
    }

    @Override
    public List<ResolveInfo> queryIntentActivities(Intent intent, int flags, String resolvedType, int userId) throws RemoteException {
        if (!userManager.exists(userId)) return Collections.emptyList();
        final String pkgName = intent.getPackage();
        ComponentName comp = intent.getComponent();
        if (comp == null) {
            if (intent.getSelector() != null) {
                intent = intent.getSelector();
                comp = intent.getComponent();
            }
        }

        if (comp != null) {
            final List<ResolveInfo> list = new ArrayList<>(1);
            final ActivityInfo ai = getActivityInfo(comp, flags, userId);
            if (ai != null) {
                
                
                
                
                final ResolveInfo ri = new ResolveInfo();
                ri.activityInfo = ai;
                list.add(ri);
            }
            return list;
        }

        
        List<ResolveInfo> result;
        synchronized (packages) {
            if (pkgName != null) {
                SandboxPackageSettings bPackageSettings = findPackage(pkgName);
                result = null;
                if (bPackageSettings != null) {
                    final SandboxPackage pkg = bPackageSettings.pkg;

                    result = componentResolver.queryActivities(
                            intent, resolvedType, flags, pkg.activities, userId);
                }
                if (result == null || result.size() == 0) {
                    
                    
                    if (result == null) {
                        result = new ArrayList<>();
                    }
                }
                return result;
            }
            return componentResolver.queryActivities(intent, resolvedType, flags, userId);
        }
    }

    @Override
    public List<ResolveInfo> queryBroadcastReceivers(Intent intent, int flags, String resolvedType, int userId) throws RemoteException {
        if (!userManager.exists(userId)) return Collections.emptyList();

        ComponentName comp = intent.getComponent();
        if (comp == null) {
            if (intent.getSelector() != null) {
                intent = intent.getSelector();
                comp = intent.getComponent();
            }
        }
        if (comp != null) {
            final List<ResolveInfo> list = new ArrayList<>(1);
            final ActivityInfo ai = getReceiverInfo(comp, flags, userId);
            if (ai != null) {
                
                
                
                
                ResolveInfo ri = new ResolveInfo();
                ri.activityInfo = ai;
                list.add(ri);
            }
            return list;
        }

        
        synchronized (packages) {
            String pkgName = intent.getPackage();
            SandboxPackageSettings bPackageSettings = findPackage(pkgName);
            if (bPackageSettings != null) {
                final SandboxPackage pkg = bPackageSettings.pkg;
                return componentResolver.queryReceivers(
                        intent, resolvedType, flags, pkg.receivers, userId);
            } else {
                return componentResolver.queryReceivers(intent, resolvedType, flags, userId);
            }
        }
    }

    @Override
    public List<ProviderInfo> queryContentProviders(String processName, int uid, int flags, int userId) throws RemoteException {
        if (!userManager.exists(userId)) return Collections.emptyList();

        List<ProviderInfo> providers = new ArrayList<>();
        if (TextUtils.isEmpty(processName))
            return providers;
        synchronized (packages) {
            providers.addAll(componentResolver.queryProviders(processName, null, flags, userId));
        }
        return providers;
    }

    @Override
    public InstallResult installPackageAsUser(String file, InstallOption option, int userId) {
        synchronized (installLock) {
            return installPackageAsUserLocked(file, option, userId);
        }
    }

    @Override
    public void uninstallPackageAsUser(String packageName, int userId) throws RemoteException {
        synchronized (installLock) {
            uninstallUserLocked(packageName, userId);
        }
    }

    private void uninstallUserLocked(String packageName, int userId) {
        SandboxPackageSettings ps = findPackage(packageName);
        if (ps == null || !ps.getInstalled(userId)) return;
        boolean removeApp = ps.getUserIds().size() <= 1;
        mutatingPackage = packageName;
        File removed = null;
        try {
            // A leftover update backup must not resurrect an intentionally uninstalled app.
            if (removeApp) PackageInstallTransaction.recoverPackage(SandboxEnvironment.getAppRootDir(), packageName);
            SandboxProcessManagerService.get().killPackageAsUser(packageName, userId);
            if (!SandboxPackageInstallerService.removeUser(ps, userId)) {
                throw new IllegalStateException("Cannot remove package data: " + packageName);
            }
            synchronized (packages) {
                if (removeApp) {
                    replacePackageLocked(ps, null);
                    try {
                        removed = PackageInstallTransaction.moveToRemoved(SandboxEnvironment.getAppRootDir(), packageName);
                    } catch (IOException failure) {
                        replacePackageLocked(null, ps);
                        throw failure;
                    }
                } else {
                    SandboxPackageUserState old = ps.userState.remove(userId);
                    if (!ps.save()) {
                        if (old != null) ps.userState.put(userId, old);
                        throw new IllegalStateException("Cannot save package user removal: " + packageName);
                    }
                }
            }
            onPackageUninstalled(packageName, removeApp, userId);
            if (removed != null) {
                try {
                    PackageInstallTransaction.remove(removed);
                } catch (IOException cleanupFailure) {
                    Slog.w(TAG, "Uninstalled package cleanup deferred: " + packageName, cleanupFailure);
                }
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot uninstall " + packageName, failure);
        } finally {
            mutatingPackage = null;
        }
    }

    @Override
    public void uninstallPackage(String packageName) {
        synchronized (installLock) {
            SandboxPackageSettings ps = findPackage(packageName);
            if (ps == null) return;
            for (int userId : ps.getUserIds()) {
                uninstallUserLocked(packageName, userId);
            }
        }
    }

    @Override
    public void clearPackage(String packageName, int userId) {
        synchronized (installLock) {
            SandboxPackageSettings ps = findPackage(packageName);
            if (ps == null || !ps.getInstalled(userId)) return;
            mutatingPackage = packageName;
            try {
                SandboxProcessManagerService.get().killPackageAsUser(packageName, userId);
                if (!SandboxPackageInstallerService.clearPackage(ps, userId)) {
                    throw new IllegalStateException("Cannot clear package data: " + packageName);
                }
            } finally {
                mutatingPackage = null;
            }
        }
    }

    @Override
    public void stopPackage(String packageName, int userId) {
        SandboxProcessManagerService.get().killPackageAsUser(packageName, userId);
    }

    @Override
    public void deleteUser(int userId) throws RemoteException {
        deleteUser(userId, () -> {});
    }

    // The user manager must not hold its own locks while waiting for mInstallLock.
    public void deleteUser(int userId, Runnable finishUserRemoval) {
        synchronized (installLock) {
            for (String packageName : new ArrayList<>(packages.keySet())) {
                uninstallUserLocked(packageName, userId);
            }
            finishUserRemoval.run();
        }
    }

    @Override
    public boolean isInstalled(String packageName, int userId) {
        if (!userManager.exists(userId)) return false;
        synchronized (packages) {
            SandboxPackageSettings ps = findPackage(packageName);
            if (ps == null)
                return false;
            return ps.getInstalled(userId);
        }
    }

    @Override
    public List<InstalledPackage> getInstalledPackagesAsUser(int userId) {
        if (!userManager.exists(userId)) return Collections.emptyList();
        synchronized (packages) {
            List<InstalledPackage> installedPackages = new ArrayList<>();
            for (SandboxPackageSettings ps : packages.values()) {
                if (ps.getInstalled(userId) && !GMSCore.isGoogleAppOrService(ps.pkg.packageName)) {
                    InstalledPackage installedPackage = new InstalledPackage();
                    installedPackage.userId = userId;
                    installedPackage.packageName = ps.pkg.packageName;
                    installedPackages.add(installedPackage);
                }
            }
            return installedPackages;
        }
    }

    @Override
    public String[] getPackagesForUid(int uid, int userId) throws RemoteException {
        if (!userManager.exists(userId)) return new String[]{};
        List<String> packages = new ArrayList<>();
        synchronized (this.packages) {
            for (SandboxPackageSettings ps : this.packages.values()) {
                if (ps.getInstalled(userId) && ps.appId == uid) packages.add(ps.pkg.packageName);
            }
        }
        if (packages.isEmpty()) {
            ProcessRecord process = SandboxProcessManagerService.get().findProcessByPid(getCallingPid());
            if (process != null) packages.add(process.getPackageName());
        }
        return packages.toArray(new String[0]);
    }

    private InstallResult installPackageAsUserLocked(String file, InstallOption option, int userId) {
        long l = System.currentTimeMillis();
        InstallResult result = new InstallResult();
        File apkFile = null;
        File stagedFile = null;
        File extractedDir = null;
        File inputDir = null;
        List<File> selectedSplits = null;
        try {
            if (file == null || option == null || userId < 0
                    || option.isFlag(InstallOption.FLAG_SYSTEM) == option.isFlag(InstallOption.FLAG_STORAGE)) {
                return result.installError("Invalid install request");
            }
            Slog.i(TAG, "installPackageAsUserLocked: userId=" + userId
                    + " uriFile=" + option.isFlag(InstallOption.FLAG_URI_FILE)
                    + " file=" + file);
            if (option.isFlag(InstallOption.FLAG_URI_FILE)) {
                Uri uri = Uri.parse(file);
                String displayName = resolveDisplayName(uri);
                boolean isApks = displayName != null && displayName.toLowerCase().endsWith(".apks");
                String suffix = isApks ? ".apks" : ".apk";
                inputDir = createInstallInputDir();
                stagedFile = new File(inputDir, "source" + suffix);
                InputStream inputStream = SandboxEngine.getContext().getContentResolver().openInputStream(uri);
                if (inputStream == null) {
                    return result.installError("openInputStream returned null for uri: " + file);
                }
                try (InputStream input = inputStream) {
                    FileUtils.writeToFile(input, stagedFile);
                }
            } else {
                stagedFile = new File(file);
            }

            if (stagedFile == null) {
                return result.installError("install source is null");
            }

            if (isApksBundle(stagedFile)) {
                if (inputDir == null) inputDir = createInstallInputDir();
                extractedDir = new File(inputDir, "extracted");
                PackageInstallTransaction.ensureDirectory(extractedDir);

                List<File> extractedApks = extractApksBundle(stagedFile, extractedDir);
                if (extractedApks == null || extractedApks.isEmpty()) {
                    return result.installError("APKS bundle: no APK files found");
                }

                apkFile = pickBaseApk(extractedApks);
                if (apkFile == null || !apkFile.exists()) {
                    return result.installError("APKS bundle: could not find base APK");
                }

                selectedSplits = selectSplitApks(extractedApks, apkFile, SandboxEngine.is64Bit());
                StringBuilder splitNames = new StringBuilder();
                if (selectedSplits != null) {
                    for (File s : selectedSplits) {
                        if (s == null) continue;
                        if (splitNames.length() > 0) splitNames.append(", ");
                        splitNames.append(s.getName());
                    }
                }
                Slog.i(TAG, "APKS bundle: base=" + apkFile.getName()
                        + " splits=" + (selectedSplits != null ? selectedSplits.size() : 0)
                        + " [" + splitNames + "]");
            } else {
                apkFile = stagedFile;
            }


            PackageInfo packageArchiveInfo = SandboxEngine.getPackageManager().getPackageArchiveInfo(apkFile.getAbsolutePath(), 0);
            if (packageArchiveInfo == null) {
                return result.installError("getPackageArchiveInfo error.Please check whether APK is normal.");
            }

            
            String packageName = packageArchiveInfo.packageName;
            if (!PackageInstallTransaction.isPackageDirectory(packageName)) return result.installError("Invalid package name");
            String hostPackageName = SandboxEngine.getHostPkg();
            if (packageName.equals(hostPackageName)) {
                return result.installError("Cannot clone the PCP host app from within the sandbox. This would create infinite recursion and is not allowed for security reasons.");
            }
            
            
            if (packageName.contains("vacancyotp") || 
                packageName.contains("vspace") || packageName.contains("virtual")) {
                
                Slog.w(TAG, "Installing potentially sandbox-related app: " + packageName + ". Proceed with caution.");
            }

            boolean support = ABIUtils.isSupport(apkFile);
            if (!support) {
                String msg = packageArchiveInfo.applicationInfo.loadLabel(SandboxEngine.getPackageManager()) + "[" + packageArchiveInfo.packageName + "]";
                return result.installError(packageArchiveInfo.packageName,
                        msg + "\n" + (SandboxEngine.is64Bit() ? "The box does not support 32-bit Application" : "The box does not support 64-bit Application"));
            }
            File parseTarget = apkFile;
            if (selectedSplits != null && !selectedSplits.isEmpty()) {
                // PackageParser validates a cluster's actual package names, versions, split names
                // and certificate consistency instead of deriving names from archive filenames.
                File cluster = new File(extractedDir, "selected");
                PackageInstallTransaction.ensureDirectory(cluster);
                File base = new File(cluster, "base.apk");
                if (!apkFile.renameTo(base)) throw new IOException("Cannot stage base APK");
                for (File split : selectedSplits) {
                    if (!ABIUtils.isSupport(split)) throw new IOException("Unsupported split ABI: " + split);
                    File target = new File(cluster, split.getName());
                    if (target.exists() || !split.renameTo(target)) {
                        throw new IOException("Missing or duplicate split APK: " + split);
                    }
                }
                parseTarget = cluster;
            }
            PackageParser.Package aPackage = parserApk(parseTarget.getAbsolutePath());
            if (aPackage == null || !packageName.equals(aPackage.packageName)) {
                return result.installError("parser apk error.");
            }
            if (selectedSplits != null && !selectedSplits.isEmpty()) {
                if (aPackage.splitCodePaths == null || aPackage.splitNames == null
                        || aPackage.splitCodePaths.length != selectedSplits.size()
                        || aPackage.splitNames.length != selectedSplits.size()) {
                    return result.installError("Incomplete parsed split metadata");
                }
                aPackage.applicationInfo.splitNames = aPackage.splitNames.clone();
                aPackage.applicationInfo.splitSourceDirs = aPackage.splitCodePaths.clone();
                aPackage.applicationInfo.splitPublicSourceDirs = aPackage.splitCodePaths.clone();
            }
            result.packageName = aPackage.packageName;

            if (option.isFlag(InstallOption.FLAG_SYSTEM)) {
                aPackage.applicationInfo = SandboxEngine.getPackageManager().getPackageInfo(aPackage.packageName, 0).applicationInfo;
            }
            if (!userManager.exists(userId)) userManager.createUser(userId);
            SandboxPackageSettings candidate = settings.getPackageLPw(aPackage.packageName, aPackage, option);
            installPreparedPackage(candidate, userId);
            return InstallResult.succeeded(candidate.pkg.packageName);
        } catch (Exception | LinkageError failure) {
            Slog.e(TAG, "Install failed", failure);
            return result.installError(failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage());
        } finally {
            if (inputDir != null) FileUtils.deleteDir(inputDir);
            Slog.d(TAG, "install finish: " + (System.currentTimeMillis() - l) + "ms");
        }
    }

    private void installPreparedPackage(SandboxPackageSettings candidate, int userId) throws Exception {
        String pkg = candidate.pkg.packageName;
        SandboxPackageSettings previous = findPackage(pkg);
        PackageInstallTransaction tx = new PackageInstallTransaction(SandboxEnvironment.getAppRootDir(), pkg);
        boolean committed = false;
        boolean closed = false;
        try {
            SandboxPackageInstallerService.preparePackage(candidate, tx.stageDirectory());
            candidate.pkg.applicationInfo = PackageManagerCompat.generateApplicationInfo(
                    candidate.pkg, 0, SandboxPackageUserState.create(), userId);
            if (candidate.pkg.applicationInfo == null) throw new IOException("Cannot build application info");
            candidate.setInstalled(true, userId);
            if (!candidate.save(new File(tx.stageDirectory(), "package.conf"))) {
                throw new IOException("Cannot save package metadata");
            }
            SandboxPackageInstallerService.prepareUser(candidate, userId);

            mutatingPackage = pkg;
            SandboxProcessManagerService.get().killAllByPackageName(pkg);
            synchronized (packages) {
                try {
                    tx.swap();
                    replacePackageLocked(previous, candidate);
                    tx.commit();
                    committed = true;
                } catch (Exception | LinkageError failure) {
                    // File rollback must complete before exposing the old registry to queries.
                    try {
                        tx.close();
                        closed = true;
                    } catch (IOException rollbackFailure) {
                        closed = true;
                        failure.addSuppressed(rollbackFailure);
                        Slog.e(TAG, "Install rollback needs restart recovery: " + pkg, rollbackFailure);
                        if (!tx.originalIsLive()) {
                            packages.remove(pkg);
                            if (previous != null) componentResolver.removeAllComponents(previous.pkg);
                            componentResolver.removeAllComponents(candidate.pkg);
                        }
                    }
                    throw failure;
                }
            }
        } finally {
            try {
                if (!closed) tx.close();
            } catch (IOException cleanupFailure) {
                // Keep recovery artifacts, never turn a committed installation into a false failure.
                Slog.w(TAG, "Install directory cleanup deferred: " + pkg, cleanupFailure);
            } finally {
                mutatingPackage = null;
            }
        }
        if (committed) onPackageInstalled(pkg, userId);
    }

    private void replacePackageLocked(SandboxPackageSettings previous, SandboxPackageSettings next) {
        try {
            if (previous != null) componentResolver.removeAllComponents(previous.pkg);
            if (next != null) {
                componentResolver.addAllComponents(next.pkg);
                packages.put(next.pkg.packageName, next);
            } else if (previous != null) {
                packages.remove(previous.pkg.packageName);
            }
        } catch (RuntimeException | LinkageError failure) {
            // The previous registry entry is still authoritative if insertion failed.
            if (next != null) componentResolver.removeAllComponents(next.pkg);
            if (previous != null) {
                componentResolver.removeAllComponents(previous.pkg);
                componentResolver.addAllComponents(previous.pkg);
            }
            throw failure;
        }
    }

    private static File createInstallInputDir() throws IOException {
        File dir = new File(SandboxEnvironment.getCacheDir(), INSTALL_INPUT_PREFIX + UUID.randomUUID());
        PackageInstallTransaction.ensureDirectory(dir);
        return dir;
    }

    private static void cleanupInstallInputs() {
        File[] dirs = SandboxEnvironment.getCacheDir().listFiles();
        if (dirs == null) return;
        for (File dir : dirs) {
            if (dir.isDirectory() && dir.getName().startsWith(INSTALL_INPUT_PREFIX)) {
                FileUtils.deleteDir(dir);
            }
        }
    }

    private String resolveDisplayName(Uri uri) {
        if (uri == null) {
            return null;
        }
        Cursor cursor = null;
        try {
            cursor = SandboxEngine.getContext()
                    .getContentResolver()
                    .query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor == null) {
                return null;
            }
            int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
            if (index < 0) {
                return null;
            }
            if (!cursor.moveToFirst()) {
                return null;
            }
            return cursor.getString(index);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private static boolean isApksBundle(File file) {
        return BundleArchiveDetector.isApksBundle(file);
    }

    private static List<File> extractApksBundle(File apksFile, File outDir) throws Exception {
        ArrayList<File> extracted = new ArrayList<>();
        try (ZipFile zipFile = new ZipFile(apksFile)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry == null || entry.isDirectory()) {
                    continue;
                }
                String name = entry.getName();
                if (TextUtils.isEmpty(name) || !name.toLowerCase().endsWith(".apk")) {
                    continue;
                }
                String safeName = safeZipEntryFileName(name);
                if (TextUtils.isEmpty(safeName)) {
                    continue;
                }
                File outFile = uniqueApkFile(outDir, safeName);
                FileUtils.copyZipEntry(zipFile, entry, outFile);
                extracted.add(outFile);
            }
        }
        return extracted;
    }

    private static File pickBaseApk(List<File> apks) {
        if (apks == null || apks.isEmpty()) {
            return null;
        }
        for (File f : apks) {
            if (f == null) continue;
            String n = f.getName();
            if (n == null) continue;
            String lower = n.toLowerCase();
            if (lower.equals("base.apk")) {
                return f;
            }
            if (lower.contains("base-master") || lower.contains("base_master") || lower.endsWith("base-master.apk")) {
                return f;
            }
        }
        File best = null;
        long bestSize = -1;
        for (File f : apks) {
            if (f == null) continue;
            long size = f.length();
            if (size > bestSize) {
                bestSize = size;
                best = f;
            }
        }
        return best;
    }

    private static List<File> selectSplitApks(List<File> apks, File baseApk, boolean is64Bit) {
        if (apks == null || apks.isEmpty() || baseApk == null) {
            return Collections.emptyList();
        }
        ArrayList<File> nonBase = new ArrayList<>();
        for (File f : apks) {
            if (f == null || f.equals(baseApk)) continue;
            nonBase.add(f);
        }
        if (nonBase.isEmpty()) {
            return Collections.emptyList();
        }

        // Heuristic split selection: pick at most one ABI, one density, one language split.
        // This mirrors typical Play/AppBundle installs and avoids loading many incompatible splits.
        File abiSplit = null;
        File densitySplit = null;
        File langSplit = null;

        String[] supportedAbis = null;
        try {
            supportedAbis = android.os.Build.SUPPORTED_ABIS;
        } catch (Throwable ignored) {
        }

        String bestAbiKey = null;
        if (supportedAbis != null) {
            for (String abi : supportedAbis) {
                if (abi == null) continue;
                String a = abi.toLowerCase();
                if (a.contains("x86") || a.contains("mips")) continue;
                boolean want64 = is64Bit;
                boolean isAbi64 = a.contains("64");
                if (want64 != isAbi64) continue;
                bestAbiKey = a.replace('-', '_');
                break;
            }
        }

        int densityDpi = 0;
        try {
            densityDpi = android.content.res.Resources.getSystem().getDisplayMetrics().densityDpi;
        } catch (Throwable ignored) {
        }

        String densityKey = null;
        if (densityDpi > 0) {
            if (densityDpi >= 560) densityKey = "xxxhdpi";
            else if (densityDpi >= 400) densityKey = "xxhdpi";
            else if (densityDpi >= 280) densityKey = "xhdpi";
            else if (densityDpi >= 200) densityKey = "hdpi";
            else densityKey = "mdpi";
        }

        String lang = null;
        try {
            lang = java.util.Locale.getDefault().getLanguage();
        } catch (Throwable ignored) {
        }

        // First pass: exact matches.
        for (File f : nonBase) {
            String n = f.getName();
            if (n == null) continue;
            String lower = n.toLowerCase();
            if (lower.contains("x86") || lower.contains("x86_64") || lower.contains("mips")) continue;

            if (abiSplit == null && bestAbiKey != null && lower.contains(bestAbiKey)) {
                // Prefer "config.<abi>.apk" but tolerate other naming.
                abiSplit = f;
                continue;
            }
            if (densitySplit == null && densityKey != null && lower.contains(densityKey)) {
                densitySplit = f;
                continue;
            }
            if (langSplit == null && lang != null && !lang.isEmpty() && lower.contains("config." + lang.toLowerCase())) {
                langSplit = f;
            }
        }

        // Fallbacks: pick any matching-arch split if no exact ABI split chosen.
        if (abiSplit == null) {
            for (File f : nonBase) {
                String n = f.getName();
                if (n == null) continue;
                String lower = n.toLowerCase();
                if (lower.contains("x86") || lower.contains("x86_64") || lower.contains("mips")) continue;
                boolean isArm64 = lower.contains("arm64") || lower.contains("arm64_v8a") || lower.contains("arm64-v8a");
                boolean isArm32 = lower.contains("armeabi") || lower.contains("armeabi_v7a") || lower.contains("armeabi-v7a");
                if (isArm64 && !is64Bit) continue;
                if (isArm32 && is64Bit) continue;
                if (isArm64 || isArm32) {
                    abiSplit = f;
                    break;
                }
            }
        }

        // Fallback: choose a "good" density split (highest first) if no exact.
        if (densitySplit == null) {
            String[] pref = new String[]{"xxxhdpi", "xxhdpi", "xhdpi", "hdpi", "mdpi", "ldpi"};
            for (String d : pref) {
                for (File f : nonBase) {
                    String n = f.getName();
                    if (n == null) continue;
                    String lower = n.toLowerCase();
                    if (lower.contains("config." + d)) {
                        densitySplit = f;
                        break;
                    }
                }
                if (densitySplit != null) break;
            }
        }

        // Fallback: english split.
        if (langSplit == null) {
            for (File f : nonBase) {
                String n = f.getName();
                if (n == null) continue;
                String lower = n.toLowerCase();
                if (lower.contains("config.en")) {
                    langSplit = f;
                    break;
                }
            }
        }

        ArrayList<File> result = new ArrayList<>();
        if (abiSplit != null) result.add(abiSplit);
        if (densitySplit != null && densitySplit != abiSplit) result.add(densitySplit);
        if (langSplit != null && langSplit != abiSplit && langSplit != densitySplit) result.add(langSplit);
        return result;
    }

    private static String stripApkExtension(String name) {
        if (name == null) return "";
        String lower = name.toLowerCase();
        if (lower.endsWith(".apk") && name.length() > 4) {
            return name.substring(0, name.length() - 4);
        }
        return name;
    }

    private static String safeZipEntryFileName(String entryName) {
        if (entryName == null) return null;
        String n = entryName.replace('\\', '/');
        int idx = n.lastIndexOf('/');
        if (idx >= 0) {
            n = n.substring(idx + 1);
        }
        if (n.contains("..") || n.contains("/") || n.contains("\\")) {
            return null;
        }
        return n;
    }

    private static File uniqueApkFile(File dir, String fileName) {
        File f = new File(dir, fileName);
        if (!f.exists()) {
            return f;
        }
        String base = stripApkExtension(fileName);
        for (int i = 1; i <= 1000; i++) {
            File candidate = new File(dir, base + "_" + i + ".apk");
            if (!candidate.exists()) {
                return candidate;
            }
        }
        return new File(dir, UUID.randomUUID().toString() + ".apk");
    }

    private PackageParser.Package parserApk(String file) {
        try {
            PackageParser parser = PackageParserCompat.createParser(new File(file));
            PackageParser.Package aPackage = PackageParserCompat.parsePackage(parser, new File(file), 0);
            PackageParserCompat.collectCertificates(parser, aPackage, 0);
            return aPackage;
        } catch (Throwable t) {
            t.printStackTrace();
        }
        return null;
    }

    static String fixProcessName(String defProcessName, String processName) {
        if (processName == null) {
            return defProcessName;
        }
        return processName;
    }

    
    private int updateFlags(int flags, int userId) {
        if ((flags & (PackageManager.MATCH_DIRECT_BOOT_UNAWARE
                | PackageManager.MATCH_DIRECT_BOOT_AWARE)) != 0) {
            
            
            
        } else {
            
            flags |= PackageManager.MATCH_DIRECT_BOOT_AWARE | MATCH_DIRECT_BOOT_UNAWARE;
        }
        return flags;
    }

    private SandboxPackageSettings findPackage(String name) {
        return name == null ? null : packages.get(name);
    }

    public int getAppId(String packageName) {
        SandboxPackageSettings bPackageSettings = findPackage(packageName);
        if (bPackageSettings != null)
            return bPackageSettings.appId;
        return -1;
    }

    Settings getSettings() {
        return settings;
    }

    public void addPackageMonitor(PackageMonitor monitor) {
        packageMonitors.add(monitor);
    }

    public void removePackageMonitor(PackageMonitor monitor) {
        packageMonitors.remove(monitor);
    }

    void onPackageUninstalled(String packageName, boolean isRemove, int userId) {
        for (PackageMonitor packageMonitor : packageMonitors) {
            try {
                packageMonitor.onPackageUninstalled(packageName, isRemove, userId);
            } catch (RuntimeException | LinkageError error) {
                Slog.w(TAG, "Package uninstall monitor failed", error);
            }
        }
        Slog.d(TAG, "onPackageUninstalled: " + packageName + ", userId: " + userId);
    }

    void onPackageInstalled(String packageName, int userId) {
        for (PackageMonitor packageMonitor : packageMonitors) {
            try {
                packageMonitor.onPackageInstalled(packageName, userId);
            } catch (RuntimeException | LinkageError error) {
                Slog.w(TAG, "Package install monitor failed", error);
            }
        }
        Slog.d(TAG, "onPackageInstalled: " + packageName + ", userId: " + userId);
    }

    public SandboxPackageSettings getSandboxPackageSetting(String packageName) {
        return findPackage(packageName);
    }

    public List<SandboxPackageSettings> getSandboxPackageSettings() {
        synchronized (packages) {
            return new ArrayList<>(packages.values());
        }
    }

    private void refreshHostPackage(String name) {
        synchronized (installLock) {
            SandboxPackageSettings previous = findPackage(name);
            if (!PackageInstallTransaction.isPackageDirectory(name)) return;
            if (previous != null && !previous.installOption.isFlag(InstallOption.FLAG_SYSTEM)) return;
            mutatingPackage = name;
            try {
                SandboxPackageSettings stored = previous;
                if (stored == null) {
                    File dir = SandboxEnvironment.getAppDir(name);
                    if (!dir.isDirectory()) return;
                    stored = settings.readPackage(dir);
                    if (!stored.installOption.isFlag(InstallOption.FLAG_SYSTEM)) return;
                    settings.rememberLoadedPackage(stored);
                }
                SandboxPackageSettings updated = settings.refreshSystemPackage(stored);
                if (updated == previous) return;
                SandboxProcessManagerService.get().killAllByPackageName(name);
                synchronized (packages) {
                    if (updated != stored && !updated.save()) throw new IOException("Cannot save refreshed package");
                    replacePackageLocked(previous, updated);
                }
                for (int userId : updated.getUserIds()) onPackageInstalled(name, userId);
            } catch (PackageManager.NameNotFoundException absent) {
                if (previous == null) return;
                SandboxProcessManagerService.get().killAllByPackageName(name);
                synchronized (packages) {
                    replacePackageLocked(previous, null);
                }
                for (int userId : previous.getUserIds()) onPackageUninstalled(name, true, userId);
            } catch (Exception | LinkageError failure) {
                Slog.w(TAG, "Cannot refresh system package " + name, failure);
            } finally {
                mutatingPackage = null;
            }
        }
    }

    @Override
    public void systemReady() {
        synchronized (installLock) {
            cleanupInstallInputs();
            File root = SandboxEnvironment.getAppRootDir();
            try {
                PackageInstallTransaction.recoverAll(root);
            } catch (IOException failure) {
                Slog.w(TAG, "Some interrupted installations could not be recovered", failure);
            }
            File[] dirs = root.listFiles();
            if (dirs == null) return;
            synchronized (packages) {
                for (File dir : dirs) {
                    if (!dir.isDirectory() || !PackageInstallTransaction.isPackageDirectory(dir.getName())) continue;
                    try {
                        SandboxPackageSettings ps = settings.readPackage(dir);
                        settings.rememberLoadedPackage(ps);
                        SandboxPackageSettings updated = settings.refreshSystemPackage(ps);
                        if (updated != ps && !updated.save()) {
                            throw new IOException("Cannot persist refreshed package");
                        }
                        if (!updated.installOption.isFlag(InstallOption.FLAG_SYSTEM)) {
                            updated.pkg.applicationInfo = PackageManagerCompat.generateApplicationInfo(
                                    updated.pkg, 0, SandboxPackageUserState.create(), 0);
                            if (updated.pkg.applicationInfo == null) throw new IOException("Invalid application info");
                        }
                        replacePackageLocked(null, updated);
                    } catch (Exception | LinkageError failure) {
                        Slog.w(TAG, "Unreadable package; preserving files: " + dir, failure);
                    }
                }
            }
        }
    }
}
