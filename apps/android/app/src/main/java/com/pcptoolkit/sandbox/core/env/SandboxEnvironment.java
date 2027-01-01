package com.pcptoolkit.sandbox.core.env;

import java.io.File;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class SandboxEnvironment {
    private static final File virtualRoot = new File(SandboxEngine.getContext().getCacheDir().getParent(), "sandbox");
    private static final File externalVirtualRoot = SandboxEngine.getContext().getExternalFilesDir("sandbox");

    public static File EMPTY_JAR = new File(getCacheDir(), "empty.apk");

    public static void load() {
        FileUtils.mkdirs(virtualRoot);
        FileUtils.mkdirs(externalVirtualRoot);
        FileUtils.mkdirs(getSystemDir());
        FileUtils.mkdirs(getCacheDir());
        FileUtils.mkdirs(getProcDir());
    }

    public static File getVirtualRoot() {
        return virtualRoot;
    }

    public static File getExternalVirtualRoot() {
        return externalVirtualRoot;
    }

    public static File getSystemDir() {
        return new File(virtualRoot, "system");
    }

    public static File getProcDir() {
        return new File(virtualRoot, "proc");
    }

    public static File getCacheDir() {
        return new File(virtualRoot, "cache");
    }

    public static File getUserInfoConf() {
        return new File(getSystemDir(), "user.conf");
    }

    public static File getAccountsConf() {
        return new File(getSystemDir(), "accounts.conf");
    }

    public static File getUidConf() {
        return new File(getSystemDir(), "uid.conf");
    }

    public static File getSharedUserConf() {
        return new File(getSystemDir(), "shared-user.conf");
    }

    public static File getPackageConf(String packageName) {
        return new File(getAppDir(packageName), "package.conf");
    }

    public static File getExternalUserDir(int userId) {
        return new File(externalVirtualRoot, "storage/emulated/" + userId + "/");
    }

    public static File getUserDir(int userId) {
        return new File(virtualRoot, "data/user/" + userId);
    }

    public static File getExternalObbDir(String packageName, int userId) {
        return new File(getExternalUserDir(userId), "Android/obb/" + packageName);
    }


    public static File getDeDataDir(String packageName, int userId) {
        return new File(virtualRoot, "data/user_de/" + userId + "/" + packageName);
    }

    public static File getExternalDataDir(String packageName, int userId) {
        return new File(getExternalUserDir(userId), "Android/data/" + packageName);
    }


    public static File getDataDir(String packageName, int userId) {
        return new File(virtualRoot, "data/user/" + userId + "/" + packageName);
    }

    public static File getProcDir(int pid) {
        File file = new File(getProcDir(), Integer.toString(pid));
        FileUtils.mkdirs(file);
        return file;
    }

    public static File getExternalDataFilesDir(String packageName, int userId) {
        return new File(getExternalDataDir(packageName, userId), "files");
    }

    public static File getDataFilesDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "files");
    }

    public static File getExternalDataCacheDir(String packageName, int userId) {
        return new File(getExternalDataDir(packageName, userId), "cache");
    }

    public static File getDataCacheDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "cache");
    }

    public static File getDataLibDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "lib");
    }

    public static File getDataDatabasesDir(String packageName, int userId) {
        return new File(getDataDir(packageName, userId), "databases");
    }

    public static File getAppRootDir() {
        return getAppDir("");
    }

    public static File getAppDir(String packageName) {
        return new File(virtualRoot, "data/app/" + packageName);
    }

    public static File getBaseApkDir(String packageName) {
        return new File(virtualRoot, "data/app/" + packageName + "/base.apk");
    }

    public static File getSplitApkDir(String packageName) {
        return new File(getAppDir(packageName), "splits");
    }

    public static File getAppLibDir(String packageName) {
        return new File(getAppDir(packageName), "lib");
    }

    public static File getXSharedPreferences(String packageName, String prefFileName) {
       return new File(SandboxEnvironment.getDataDir(packageName, SandboxEngine.getUserId()), "shared_prefs/" + prefFileName + ".xml");
    }
}
