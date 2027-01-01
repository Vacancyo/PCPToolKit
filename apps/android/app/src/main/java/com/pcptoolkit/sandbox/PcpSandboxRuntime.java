// SPDX-License-Identifier: GPL-3.0-or-later
package com.pcptoolkit.sandbox;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.io.File;
import java.util.List;

import com.pcptoolkit.sandbox.app.configuration.ClientConfiguration;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.entity.pm.InstallResult;
import com.pcptoolkit.sandbox.framework.provider.FileProvider;

/**
 * Host-facing API for PCP's integrated sandbox subsystem.
 * The app never needs the engine singleton or Binder manager implementations.
 */
public final class PcpSandboxRuntime {
    private PcpSandboxRuntime() {}

    public static void attach(Application application, Context base) {
        SandboxEngine engine = SandboxEngine.get();
        engine.onBeforeMainApplicationAttach(application, base);
        engine.doAttachBaseContext(base, new ClientConfiguration() {
            @Override public String getHostPackageName() {
                return base.getPackageName();
            }
        });
        engine.onAfterMainApplicationAttach(application, base);
    }

    public static void create() {
        SandboxEngine.get().doCreate();
    }

    public static Context getContext() {
        return SandboxEngine.getContext();
    }

    public static String getHostPackageName() {
        return SandboxEngine.getHostPkg();
    }

    public static PackageManager getHostPackageManager() {
        return SandboxEngine.getPackageManager();
    }

    public static List<ApplicationInfo> listInstalledApplications(int flags, int userId) {
        return SandboxEngine.get().getInstalledApplications(flags, userId);
    }

    public static boolean isInstalled(String packageName, int userId) {
        return SandboxEngine.getSandboxPackageManager().isInstalledStrict(packageName, userId);
    }

    public static InstallResult installPackage(File archive, int userId) {
        return SandboxEngine.get().installPackageAsUser(archive, userId);
    }

    public static void uninstallPackage(String packageName, int userId) {
        SandboxEngine.get().uninstallPackageAsUser(packageName, userId);
    }

    public static boolean hasLaunchActivity(String packageName, int userId) {
        return SandboxEngine.getSandboxPackageManager().getLaunchIntentForPackage(packageName, userId) != null;
    }

    public static boolean launchPackage(String packageName, int userId) {
        return SandboxEngine.get().launchApk(packageName, userId);
    }

    public static void stopPackage(String packageName, int userId) {
        SandboxEngine.get().stopPackage(packageName, userId);
    }

    public static PackageInfo getPackageInfo(String packageName, int flags, int userId) {
        return SandboxEngine.getSandboxPackageManager().getPackageInfo(packageName, flags, userId);
    }

    public static int queryGameTaskState(String packageName, int userId) {
        return SandboxEngine.getSandboxActivityManager().queryGameTaskState(packageName, userId);
    }

    public static int bringGameTaskToFront(String packageName, int userId) {
        return SandboxEngine.getSandboxActivityManager().bringGameTaskToFront(packageName, userId);
    }

    public static void setGameSpeed(float speed) {
        SandboxEngine.getSandboxActivityManager().setGameSpeed(speed);
    }

    public static File getAppDirectory(String packageName) {
        return SandboxEnvironment.getAppDir(packageName);
    }

    public static File getDataDirectory(String packageName, int userId) {
        return SandboxEnvironment.getDataDir(packageName, userId);
    }

    public static File getExternalRoot() {
        return SandboxEnvironment.getExternalVirtualRoot();
    }

    public static File getExternalDataDirectory(String packageName, int userId) {
        return SandboxEnvironment.getExternalDataDir(packageName, userId);
    }

    public static Uri getShareUri(Context context, File file) {
        return FileProvider.getUriForFile(context, context.getPackageName() + ".sandbox.FileProvider", file);
    }
}
