package com.pcptoolkit.sandbox.core.system.pm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ConfigurationInfo;
import android.content.pm.FeatureInfo;
import android.content.pm.InstrumentationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.content.pm.PermissionInfo;
import android.content.pm.ProviderInfo;
import android.content.pm.ServiceInfo;
import android.content.res.AssetManager;
import android.content.res.Resources;
import android.os.Build;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;

import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorApplicationInfoL;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorApplicationInfoN;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParserSigningDetails;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorSigningInfo;
import com.pcptoolkit.sandbox.mirror.android.content.res.MirrorAssetManager;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.env.AppSystemEnv;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.ArrayUtils;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


@SuppressLint({"SdCardPath", "NewApi"})
public class PackageManagerCompat {

    public static PackageInfo generatePackageInfo(SandboxPackageSettings ps, int flags, SandboxPackageUserState state, int userId) {
        if (ps == null) {
            return null;
        }
        SandboxPackage p = ps.pkg;
        if (p != null) {
            PackageInfo packageInfo = null;
            try {
                packageInfo = generatePackageInfo(p, flags, 0, 0, state, userId);
            } catch (Throwable ignored) {
            }
            return packageInfo;
        }
        return null;
    }

    public static PackageInfo generatePackageInfo(SandboxPackage p, int flags, long firstInstallTime, long lastUpdateTime, SandboxPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, p.applicationInfo)) {
            return null;
        }

        PackageInfo pi = new PackageInfo();
        pi.packageName = p.packageName;
        pi.versionCode = p.versionCode;
        pi.versionName = p.versionName;
        pi.sharedUserId = p.sharedUserId;
        pi.sharedUserLabel = p.sharedUserLabel;
        pi.applicationInfo = generateApplicationInfo(p, flags, state, userId);

        pi.firstInstallTime = firstInstallTime;
        pi.lastUpdateTime = lastUpdateTime;
        if (!p.requestedPermissions.isEmpty()) {
            String[] requestedPermissions = new String[p.requestedPermissions.size()];
            p.requestedPermissions.toArray(requestedPermissions);
            pi.requestedPermissions = requestedPermissions;
        }

        if ((flags & PackageManager.GET_GIDS) != 0) {
            pi.gids = new int[]{};
        }
        if ((flags & PackageManager.GET_CONFIGURATIONS) != 0) {
            int N = p.configPreferences != null ? p.configPreferences.size() : 0;
            if (N > 0) {
                pi.configPreferences = new ConfigurationInfo[N];
                p.configPreferences.toArray(pi.configPreferences);
            }
            N = p.reqFeatures != null ? p.reqFeatures.size() : 0;
            if (N > 0) {
                pi.reqFeatures = new FeatureInfo[N];
                p.reqFeatures.toArray(pi.reqFeatures);
            }
        }
        if ((flags & PackageManager.GET_ACTIVITIES) != 0) {
            pi.activities = null;
            final int N = p.activities.size();
            if (N > 0) {
                int num = 0;
                final ActivityInfo[] res = new ActivityInfo[N];
                for (int i = 0; i < N; i++) {
                    final SandboxPackage.Activity a = p.activities.get(i);
                    res[num++] = generateActivityInfo(a, flags, state, userId);
                }
                pi.activities = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_RECEIVERS) != 0) {
            pi.receivers = null;
            final int N = p.receivers.size();
            if (N > 0) {
                int num = 0;
                final ActivityInfo[] res = new ActivityInfo[N];
                for (int i = 0; i < N; i++) {
                    final SandboxPackage.Activity a = p.receivers.get(i);
                    res[num++] = generateActivityInfo(a, flags, state, userId);
                }
                pi.receivers = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_SERVICES) != 0) {
            pi.services = null;
            final int N = p.services.size();
            if (N > 0) {
                int num = 0;
                final ServiceInfo[] res = new ServiceInfo[N];
                for (int i = 0; i < N; i++) {
                    final SandboxPackage.Service s = p.services.get(i);
                    
                    ServiceInfo serviceInfo = generateServiceInfo(s, flags, state, userId);
                    if(serviceInfo == null) continue;
                    if ((flags & PackageManager.GET_META_DATA) != 0) {
                        if(serviceInfo.metaData != null){
                            res[num++] = serviceInfo;
                        }
                    }else{
                        res[num++] = serviceInfo;
                    }
                }
                pi.services = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_PROVIDERS) != 0) {
            pi.providers = null;
            final int N = p.providers.size();
            if (N > 0) {
                int num = 0;
                final ProviderInfo[] res = new ProviderInfo[N];
                for (int i = 0; i < N; i++) {
                    final SandboxPackage.Provider pr = p.providers.get(i);
                    ProviderInfo providerInfo = generateProviderInfo(pr, flags, state, userId);
                    if (providerInfo != null) {
                        res[num++] = providerInfo;
                    }
                }
                pi.providers = ArrayUtils.trimToSize(res, num);
            }
        }
        if ((flags & PackageManager.GET_INSTRUMENTATION) != 0) {
            pi.instrumentation = null;
            int N = p.instrumentation.size();
            if (N > 0) {
                pi.instrumentation = new InstrumentationInfo[N];
                for (int i = 0; i < N; i++) {
                    pi.instrumentation[i] = generateInstrumentationInfo(
                            p.instrumentation.get(i), flags);
                }
            }
        }
        if ((flags & PackageManager.GET_PERMISSIONS) != 0) {
            pi.permissions = null;
            int N = p.permissions.size();
            if (N > 0) {
                pi.permissions = new PermissionInfo[N];
                for (int i = 0; i < N; i++) {
                    pi.permissions[i] = generatePermissionInfo(p.permissions.get(i), flags);
                }
            }
            pi.requestedPermissions = null;
            N = p.requestedPermissions.size();
            if (N > 0) {
                pi.requestedPermissions = new String[N];
                pi.requestedPermissionsFlags = new int[N];
                for (int i = 0; i < N; i++) {
                    final String perm = p.requestedPermissions.get(i);
                    pi.requestedPermissions[i] = perm;
                    




                }
            }
        }
        PackageInfo base = null;
        try {
            base = SandboxEngine.getContext().getPackageManager().getPackageInfo(p.packageName, flags);
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        if ((flags & PackageManager.GET_SIGNATURES) != 0) {
            if (base == null) {
                pi.signatures = p.signatures;
            } else {
                pi.signatures = base.signatures;
            }
        }
        if (BuildCompat.isPie()) {
            if ((flags & PackageManager.GET_SIGNING_CERTIFICATES) != 0) {
                if (base == null) {
                    PackageParser.SigningDetails signingDetails = PackageParser.SigningDetails.UNKNOWN;
                    MirrorPackageParserSigningDetails.get(signingDetails)._set_signatures(p.signingDetails.signatures);
                    pi.signingInfo = MirrorSigningInfo.get()._new(signingDetails);
                } else {
                    pi.signingInfo = base.signingInfo;
                }
            }
        }
        return pi;
    }

    public static ActivityInfo generateActivityInfo(SandboxPackage.Activity a, int flags, SandboxPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, a.info.applicationInfo)) {
            return null;
        }
        
        ActivityInfo ai = new ActivityInfo(a.info);
        ai.metaData = a.metaData;
        ai.processName = SandboxPackageManagerService.fixProcessName(ai.packageName, ai.processName);
        ai.applicationInfo = generateApplicationInfo(a.owner, flags, state, userId);

        // Activity-alias support: some apps use <activity-alias android:name=".InternalLauncher"
        // with android:targetActivity pointing at the real Activity class.
        // If we return the alias name as the class to instantiate, ActivityThread will crash with CNFE.
        if (ai.targetActivity != null && !ai.targetActivity.isEmpty()) {
            String target = ai.targetActivity;
            if (target.startsWith(".")) {
                target = ai.packageName + target;
            } else if (target.indexOf('.') < 0) {
                target = ai.packageName + "." + target;
            }
            ai.name = target;
        }
        return ai;
    }

    public static ServiceInfo generateServiceInfo(SandboxPackage.Service s, int flags, SandboxPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, s.info.applicationInfo)) {
            return null;
        }
        
        ServiceInfo si = new ServiceInfo(s.info);
        si.metaData = s.metaData;
        si.processName = SandboxPackageManagerService.fixProcessName(si.packageName, si.processName);
        si.applicationInfo = generateApplicationInfo(s.owner, flags, state, userId);
        return si;
    }

    public static ProviderInfo generateProviderInfo(SandboxPackage.Provider p, int flags, SandboxPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, p.info.applicationInfo)) {
            return null;
        }
        
        ProviderInfo pi = new ProviderInfo(p.info);
        if (pi.authority == null)
            return null;
        pi.metaData = p.metaData;
        pi.processName = SandboxPackageManagerService.fixProcessName(pi.packageName, pi.processName);
        if ((flags & PackageManager.GET_URI_PERMISSION_PATTERNS) == 0) {
            pi.uriPermissionPatterns = null;
        }
        pi.applicationInfo = generateApplicationInfo(p.owner, flags, state, userId);
        return pi;
    }

    public static PermissionInfo generatePermissionInfo(
            SandboxPackage.Permission p, int flags) {
        if (p == null) return null;
        if ((flags & PackageManager.GET_META_DATA) == 0) {
            return p.info;
        }
        PermissionInfo pi = new PermissionInfo(p.info);
        pi.metaData = p.metaData;
        return pi;
    }

    public static InstrumentationInfo generateInstrumentationInfo(
            SandboxPackage.Instrumentation i, int flags) {
        if (i == null) return null;
        if ((flags & PackageManager.GET_META_DATA) == 0) {
            return i.info;
        }
        InstrumentationInfo ii = new InstrumentationInfo(i.info);
        ii.metaData = i.metaData;
        return ii;
    }

    public static ApplicationInfo generateApplicationInfo(SandboxPackage p, int flags, SandboxPackageUserState state, int userId) {
        if (!checkUseInstalledOrHidden(flags, state, p.applicationInfo)) {
            return null;
        }
        ApplicationInfo baseApplication;
        try {
            baseApplication = SandboxEngine.getPackageManager().getApplicationInfo(SandboxEngine.getHostPkg(), flags);
        } catch (Exception e) {
            return null;
        }
        String sourceDir = p.baseCodePath;
        if (p.applicationInfo == null) {
            p.applicationInfo = SandboxEngine.getPackageManager()
                    .getPackageArchiveInfo(sourceDir, 0).applicationInfo;
        }
        ApplicationInfo ai = new ApplicationInfo(p.applicationInfo);
        if ((flags & PackageManager.GET_META_DATA) != 0) {
            ai.metaData = p.appMetaData;
        }
        ai.dataDir = SandboxEnvironment.getDataDir(ai.packageName, userId).getAbsolutePath();
        if (!p.installOption.isFlag(InstallOption.FLAG_SYSTEM)) {
            ai.nativeLibraryDir = SandboxEnvironment.getAppLibDir(ai.packageName).getAbsolutePath();
        }
        ai.processName = SandboxPackageManagerService.fixProcessName(p.packageName, ai.packageName);
        ai.publicSourceDir = sourceDir;
        ai.sourceDir = sourceDir;
        ai.uid = p.extras.appId;
        if (p.installOption.isFlag(InstallOption.FLAG_SYSTEM)) hydrateSplitApkPathsFromHost(ai);


        if (BuildCompat.isL()) {
            MirrorApplicationInfoL.get(ai)._set_primaryCpuAbi(Build.CPU_ABI);
            MirrorApplicationInfoL.get(ai)._set_scanPublicSourceDir(MirrorApplicationInfoL.get(baseApplication).scanPublicSourceDir());
            MirrorApplicationInfoL.get(ai)._set_scanSourceDir(MirrorApplicationInfoL.get(baseApplication).scanSourceDir());
        }
        if (BuildCompat.isN()) {
            ai.deviceProtectedDataDir = SandboxEnvironment.getDeDataDir(p.packageName, userId).getAbsolutePath();

            if (MirrorApplicationInfoN.get(ai)._check_deviceEncryptedDataDir() != null) {
                MirrorApplicationInfoN.get(ai)._set_deviceEncryptedDataDir(ai.deviceProtectedDataDir);
            }
            if (MirrorApplicationInfoN.get(ai)._check_credentialEncryptedDataDir() != null) {
                MirrorApplicationInfoN.get(ai)._set_credentialEncryptedDataDir(ai.dataDir);
            }
            if (MirrorApplicationInfoN.get(ai)._check_deviceProtectedDataDir() != null) {
                MirrorApplicationInfoN.get(ai)._set_deviceProtectedDataDir(ai.deviceProtectedDataDir);
            }
            if (MirrorApplicationInfoN.get(ai)._check_credentialProtectedDataDir() != null) {
                MirrorApplicationInfoN.get(ai)._set_credentialProtectedDataDir(ai.dataDir);
            }
        }
        fixJar(ai);
        return ai;
    }

    private static void hydrateSplitApkPathsFromHost(ApplicationInfo ai) {
        if (ai == null) {
            return;
        }
        if (ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0) {
            return;
        }

        try {
            ApplicationInfo hostAi = resolveHostInstalledApplicationInfo(ai.packageName);
            if (hostAi == null || hostAi.splitSourceDirs == null || hostAi.splitSourceDirs.length == 0) {
                return;
            }

            ai.splitSourceDirs = hostAi.splitSourceDirs;
            ai.splitPublicSourceDirs = hostAi.splitPublicSourceDirs != null
                    ? hostAi.splitPublicSourceDirs
                    : hostAi.splitSourceDirs;
            ai.splitNames = hostAi.splitNames;
        } catch (Throwable ignored) {
        }
    }

    private static ApplicationInfo resolveHostInstalledApplicationInfo(String packageName) {
        if (packageName == null) {
            return null;
        }

        PackageManager pm = SandboxEngine.getPackageManager();
        if (pm == null) {
            return null;
        }

        int hostUserId = SandboxEngine.getHostUserId();
        if (hostUserId >= 0) {
            try {
                Method asUser = pm.getClass().getMethod("getApplicationInfoAsUser", String.class, int.class, int.class);
                asUser.setAccessible(true);
                Object info = asUser.invoke(pm, packageName, 0, hostUserId);
                if (info instanceof ApplicationInfo) {
                    return (ApplicationInfo) info;
                }
            } catch (Throwable ignored) {
            }
        }

        try {
            return pm.getApplicationInfo(packageName, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean checkUseInstalledOrHidden(int flags, SandboxPackageUserState state,
                                                     ApplicationInfo appInfo) {
        if (AppSystemEnv.isBlackPackage(appInfo.packageName))
            return false;
        
        if (!state.installed || state.hidden) {
            return false;
        }
        return true;
    }

    private static void fixJar(ApplicationInfo info) {
        String APACHE_LEGACY_JAR = "/system/framework/org.apache.http.legacy.boot.jar";
        String APACHE_LEGACY_JAR_Q = "/system/framework/org.apache.http.legacy.jar";
        Set<String> sharedLibraryFileList = new HashSet<>();
        if (BuildCompat.isQ()) {
            if (!FileUtils.isExist(APACHE_LEGACY_JAR_Q)) {
                sharedLibraryFileList.add(APACHE_LEGACY_JAR);
            } else {
                sharedLibraryFileList.add(APACHE_LEGACY_JAR_Q);
            }
        } else {
            sharedLibraryFileList.add(APACHE_LEGACY_JAR);
        }





        info.sharedLibraryFiles = sharedLibraryFileList.toArray(new String[]{});
    }

    public static Resources getResources(Context context, ApplicationInfo appInfo) {
        SandboxPackageSettings ps = SandboxPackageManagerService.get().getSandboxPackageSetting(appInfo.packageName);
        if (ps != null) {
            AssetManager assets = MirrorAssetManager.get()._new();
            MirrorAssetManager.get(assets).addAssetPath(ps.pkg.baseCodePath);
            Resources hostRes = context.getResources();
            return new Resources(assets, hostRes.getDisplayMetrics(), hostRes.getConfiguration());
        }
        return null;
    }
}
