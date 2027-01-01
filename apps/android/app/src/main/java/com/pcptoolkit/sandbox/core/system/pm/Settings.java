package com.pcptoolkit.sandbox.core.system.pm;


import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageParser;
import android.os.Parcel;
import android.os.Process;
import android.util.AtomicFile;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.Slog;
import com.pcptoolkit.sandbox.compat.android.PackageParserCompat;


 class Settings {
    public static final String TAG = "Settings";

    // Process registry reads app IDs while holding its own lock; they must not take mPackages.
    final Map<String, SandboxPackageSettings> packages = new ConcurrentHashMap<>();
    private final Map<String, Integer> appIds = new HashMap<>();
    private final Map<String, SharedUserSetting> sharedUsers = SharedUserSetting.sharedUsers;
    private int currUid = 0;

    public Settings() {
        synchronized (packages) {
            loadUidLP();
            SharedUserSetting.loadSharedUsers();
        }
    }

    SandboxPackageSettings getPackageLPw(String name, PackageParser.Package aPackage, InstallOption installOption) {
        SandboxPackageSettings pkgSettings;
        SandboxPackageSettings origSettings = new SandboxPackageSettings();
        origSettings.pkg = new SandboxPackage(aPackage);
        origSettings.pkg.installOption = installOption;
        origSettings.installOption = installOption;
        origSettings.pkg.extras = origSettings;
        synchronized (packages) {
            pkgSettings = packages.get(name);
            if (pkgSettings != null) {
                if (!Objects.equals(pkgSettings.pkg.sharedUserId, origSettings.pkg.sharedUserId)) {
                    throw new IllegalArgumentException("Cannot change shared user during update");
                }
                origSettings.appId = pkgSettings.appId;
                for (Map.Entry<Integer, SandboxPackageUserState> entry : pkgSettings.userState.entrySet()) {
                    origSettings.userState.put(entry.getKey(), new SandboxPackageUserState(entry.getValue()));
                }
            } else {
                boolean b = registerAppIdLPw(origSettings);
                if (!b) {
                    throw new RuntimeException("registerAppIdLPw err.");
                }
            }
        }
        return origSettings;
    }

    private boolean registerAppIdLPw(SandboxPackageSettings ps) {
        String sharedUserId = ps.pkg.sharedUserId;
        SharedUserSetting shared = sharedUserId == null ? null : sharedUsers.get(sharedUserId);
        if (shared != null) {
            ps.appId = shared.userId;
            return ps.appId >= Process.FIRST_APPLICATION_UID;
        }
        ps.appId = acquireAndRegisterNewAppIdLPw(ps);
        if (ps.appId < 0 || !saveUidLP()) return false;
        if (sharedUserId != null) {
            shared = new SharedUserSetting(sharedUserId);
            shared.userId = ps.appId;
            sharedUsers.put(sharedUserId, shared);
            if (!SharedUserSetting.saveSharedUsers()) {
                sharedUsers.remove(sharedUserId);
                return false;
            }
        }
        return true;
    }

    private int acquireAndRegisterNewAppIdLPw(SandboxPackageSettings ps) {
        Integer offset = appIds.get(ps.pkg.packageName);
        if (offset != null && offset >= 0
                && offset <= Process.LAST_APPLICATION_UID - Process.FIRST_APPLICATION_UID) {
            int uid = Process.FIRST_APPLICATION_UID + offset;
            boolean inUse = false;
            for (SandboxPackageSettings installed : packages.values()) {
                if (installed.appId == uid) { inUse = true; break; }
            }
            if (!inUse) {
                for (SharedUserSetting shared : sharedUsers.values()) {
                    if (shared.userId == uid) { inUse = true; break; }
                }
            }
            if (!inUse) return uid;
        }
        if (currUid >= Process.LAST_APPLICATION_UID - Process.FIRST_APPLICATION_UID) return -1;
        currUid++;
        appIds.put(ps.pkg.packageName, currUid);
        return Process.FIRST_APPLICATION_UID + currUid;
    }

    // package.conf is authoritative for existing packages, including devices with an old UID file.
    void rememberLoadedPackage(SandboxPackageSettings ps) {
        int offset = ps.appId - Process.FIRST_APPLICATION_UID;
        if (offset >= 0 && offset <= Process.LAST_APPLICATION_UID - Process.FIRST_APPLICATION_UID) {
            currUid = Math.max(currUid, offset);
            appIds.put(ps.pkg.packageName, offset);
            if (ps.pkg.sharedUserId != null) {
                SharedUserSetting shared = sharedUsers.get(ps.pkg.sharedUserId);
                if (shared == null || shared.userId != ps.appId) {
                    shared = new SharedUserSetting(ps.pkg.sharedUserId);
                    shared.userId = ps.appId;
                    sharedUsers.put(ps.pkg.sharedUserId, shared);
                }
            }
        }
    }

    private boolean saveUidLP() {
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeInt(currUid);
            parcel.writeMap(appIds);
            FileUtils.writeAtomicParcel(SandboxEnvironment.getUidConf(), parcel);
            return true;
        } catch (Exception e) {
            Slog.w(TAG, "Unable to save UID allocation", e);
            return false;
        } finally {
            parcel.recycle();
        }
    }

    private void loadUidLP() {
        Parcel parcel = Parcel.obtain();
        try {
            byte[] uidBytes = new AtomicFile(SandboxEnvironment.getUidConf()).readFully();
            if (uidBytes == null || uidBytes.length == 0) {
                
                return;
            }
            
            parcel.unmarshall(uidBytes, 0, uidBytes.length);
            parcel.setDataPosition(0);

            currUid = Math.max(0, parcel.readInt());
            Map<?, ?> loaded = parcel.readHashMap(HashMap.class.getClassLoader());
            appIds.clear();
            if (loaded != null) {
                for (Map.Entry<?, ?> entry : loaded.entrySet()) {
                    if (entry.getKey() instanceof String && entry.getValue() instanceof Integer) {
                        int offset = (Integer) entry.getValue();
                        if (offset >= 0 && offset <= Process.LAST_APPLICATION_UID - Process.FIRST_APPLICATION_UID) {
                            appIds.put((String) entry.getKey(), offset);
                            currUid = Math.max(currUid, offset);
                        }
                    }
                }
            }
        } catch (FileNotFoundException absent) {
            // First run.
        } catch (Exception e) {
            Slog.w(TAG, "Unreadable UID metadata; rebuilding from installed packages", e);
            currUid = 0;
            appIds.clear();
        } finally {
            parcel.recycle();
        }
    }

    // Read once at startup. Do not rewrite unchanged metadata or delete unreadable files.
    SandboxPackageSettings readPackage(File app) throws IOException {
        Parcel parcel = Parcel.obtain();
        try {
            byte[] bytes = new AtomicFile(new File(app, "package.conf")).readFully();
            parcel.unmarshall(bytes, 0, bytes.length);
            parcel.setDataPosition(0);
            SandboxPackageSettings ps = new SandboxPackageSettings(parcel);
            if (ps.pkg == null || !app.getName().equals(ps.pkg.packageName)
                    || ps.installOption == null || ps.pkg.applicationInfo == null) {
                throw new IOException("Invalid package metadata: " + app);
            }
            ps.pkg.extras = ps;
            return ps;
        } finally {
            parcel.recycle();
        }
    }

    SandboxPackageSettings refreshSystemPackage(SandboxPackageSettings old) throws Exception {
        if (!old.installOption.isFlag(InstallOption.FLAG_SYSTEM)) return old;
        PackageInfo info = SandboxEngine.getPackageManager().getPackageInfo(
                old.pkg.packageName, PackageManager.GET_META_DATA);
        if (info.applicationInfo.sourceDir.equals(old.pkg.baseCodePath)) return old;
        PackageParser.Package parsed = parserApk(info.applicationInfo.sourceDir);
        if (parsed == null) throw new IOException("Cannot parse updated system package");
        parsed.applicationInfo = info.applicationInfo;
        SandboxPackageSettings updated = new SandboxPackageSettings();
        updated.pkg = new SandboxPackage(parsed);
        updated.installOption = old.installOption;
        updated.pkg.installOption = old.installOption;
        updated.pkg.extras = updated;
        updated.appId = old.appId;
        for (Map.Entry<Integer, SandboxPackageUserState> entry : old.userState.entrySet()) {
            updated.userState.put(entry.getKey(), new SandboxPackageUserState(entry.getValue()));
        }
        return updated;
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
}
