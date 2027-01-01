package com.pcptoolkit.sandbox.core;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Environment;
import android.os.Process;
import android.text.TextUtils;

import java.io.File;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.pcptoolkit.sandbox.SandboxEngine;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.TrieTree;


@SuppressLint("SdCardPath")
public class IOCore {
    public static final String TAG = "IOCore";

    private static final IOCore INSTANCE = new IOCore();
    private static final TrieTree trieTree = new TrieTree();
    private static final TrieTree blockedPathTree = new TrieTree();
    private final Map<String, String> redirectMap = new LinkedHashMap<>();


    public static IOCore get() {
        return INSTANCE;
    }

    
    public void addRedirect(String origPath, String redirectPath) {
        if (TextUtils.isEmpty(origPath) || TextUtils.isEmpty(redirectPath) || redirectMap.get(origPath) != null)
            return;
        
        trieTree.add(origPath);
        redirectMap.put(origPath, redirectPath);
        File redirectFile = new File(redirectPath);
        if (!redirectFile.exists()) {
            FileUtils.mkdirs(redirectPath);
        }
        NativeCore.addIORule(origPath, redirectPath);
    }

    public void addBlackRedirect(String path) {
        if (TextUtils.isEmpty(path))
            return;
        blockedPathTree.add(path);
    }

    public String redirectPath(String path) {
        if (TextUtils.isEmpty(path))
            return path;
        if (path.contains("/com.pcptoolkit.app/sandbox/")
                || path.contains("/com.pcptoolkit.app/files/sandbox/")) {
            return path;
        }
        String search = blockedPathTree.search(path);
        if (!TextUtils.isEmpty(search))
            return search;

        
        String key = trieTree.search(path);
        if (!TextUtils.isEmpty(key))
            path = path.replace(key, Objects.requireNonNull(redirectMap.get(key)));

        return path;
    }

    public File redirectPath(File path) {
        if (path == null)
            return null;
        String pathStr = path.getAbsolutePath();
        return new File(redirectPath(pathStr));
    }

    

    public void enableRedirect(Context context) {
        Map<String, String> rule = new LinkedHashMap<>();
        Set<String> blackRule = new HashSet<>();
        String packageName = context.getPackageName();

        try {
            int sandboxUserId = SandboxEngine.getUserId();
            ApplicationInfo packageInfo = SandboxEngine.getSandboxPackageManager().getApplicationInfo(packageName, PackageManager.GET_META_DATA, sandboxUserId);
            int systemUserId = SandboxEngine.getHostUserId();
            String dataPath = "/data/data/" + packageName;
            String userDataPath = "/data/user/" + systemUserId + "/" + packageName;
            rule.put(dataPath + "/lib", packageInfo.nativeLibraryDir);
            rule.put(userDataPath + "/lib", packageInfo.nativeLibraryDir);

            rule.put(dataPath, packageInfo.dataDir);
            rule.put(userDataPath, packageInfo.dataDir);

            
            File profilesRoot = new File(SandboxEnvironment.getVirtualRoot(), "profiles");
            FileUtils.mkdirs(profilesRoot.getAbsolutePath());
            
            String systemProfilesPath = "/data/misc/profiles";
            rule.put(systemProfilesPath, profilesRoot.getAbsolutePath());

            String profileSuffix = sandboxUserId + "/" + packageName;
            String curProfile = "cur/" + profileSuffix;
            String refProfile = "ref/" + profileSuffix;
            File profilesCurDir = new File(profilesRoot, curProfile);
            File profilesRefDir = new File(profilesRoot, refProfile);
            FileUtils.mkdirs(profilesCurDir.getAbsolutePath());
            FileUtils.mkdirs(profilesRefDir.getAbsolutePath());
            rule.put(systemProfilesPath + "/" + curProfile, profilesCurDir.getAbsolutePath());
            rule.put(systemProfilesPath + "/" + refProfile, profilesRefDir.getAbsolutePath());

            if (SandboxEngine.getContext().getExternalCacheDir() != null && context.getExternalCacheDir() != null) {
                String externalPath = SandboxEnvironment.getExternalUserDir(sandboxUserId).getAbsolutePath();
                String emulatedPath = "/storage/emulated/" + systemUserId;

                rule.put("/sdcard", externalPath);
                rule.put(emulatedPath, externalPath);

                blackRule.add("/sdcard/Pictures");
                blackRule.add(emulatedPath + "/Pictures");
            }
            if (SandboxEngine.get().isHideRoot()) {
                hideRoot(rule);
            }
            proc(rule);
        } catch (Exception e) {
            e.printStackTrace();
        }
        for (Map.Entry<String, String> entry : rule.entrySet()) {
            get().addRedirect(entry.getKey(), entry.getValue());
        }
        for (String s : blackRule) {
            get().addBlackRedirect(s);
        }
        NativeCore.enableIO();
    }

    private void hideRoot(Map<String, String> rule) {
        rule.put("/system/app/Superuser.apk", "/system/app/Superuser.apk-fake");
        rule.put("/sbin/su", "/sbin/su-fake");
        rule.put("/system/bin/su", "/system/bin/su-fake");
        rule.put("/system/xbin/su", "/system/xbin/su-fake");
        rule.put("/data/local/xbin/su", "/data/local/xbin/su-fake");
        rule.put("/data/local/bin/su", "/data/local/bin/su-fake");
        rule.put("/system/sd/xbin/su", "/system/sd/xbin/su-fake");
        rule.put("/system/bin/failsafe/su", "/system/bin/failsafe/su-fake");
        rule.put("/data/local/su", "/data/local/su-fake");
        rule.put("/su/bin/su", "/su/bin/su-fake");
    }

    private void proc(Map<String, String> rule) {
        int appPid = SandboxEngine.getAppPid();
        int pid = Process.myPid();
        String selfProc = "/proc/self/";
        String proc = "/proc/" + pid + "/";

        String cmdline = new File(SandboxEnvironment.getProcDir(appPid), "cmdline").getAbsolutePath();
        rule.put(proc + "cmdline", cmdline);
        rule.put(selfProc + "cmdline", cmdline);
    }
}
