package com.pcptoolkit.sandbox.core.system.pm.installer;

import java.io.File;
import java.io.IOException;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.NativeUtils;

public final class CopyExecutor {
    public void prepare(SandboxPackageSettings ps, File stage) throws Exception {
        String packageName = ps.pkg.packageName;
        File libDir = new File(stage, "lib");
        mkdir(libDir);
        if (ps.installOption.isFlag(InstallOption.FLAG_SYSTEM)) return;
        if (!ps.installOption.isFlag(InstallOption.FLAG_STORAGE)) {
            throw new IOException("Unsupported install option");
        }

        File base = new File(ps.pkg.baseCodePath);
        File stagedBase = new File(stage, "base.apk");
        copyApk(base, stagedBase);
        NativeUtils.copyNativeLib(stagedBase, libDir);

        String[] splits = ps.pkg.applicationInfo.splitSourceDirs;
        String[] names = ps.pkg.applicationInfo.splitNames;
        if (splits != null && splits.length > 0) {
            if (names == null || names.length != splits.length) {
                throw new IOException("Invalid split APK metadata");
            }
            File splitDir = new File(stage, "splits");
            mkdir(splitDir);
            String[] finalSplits = new String[splits.length];
            for (int i = 0; i < splits.length; i++) {
                File source = new File(splits[i]);
                File target = new File(splitDir, source.getName());
                copyApk(source, target);
                NativeUtils.copyNativeLib(target, libDir);
                finalSplits[i] = new File(SandboxEnvironment.getSplitApkDir(packageName),
                        target.getName()).getAbsolutePath();
            }
            ps.pkg.applicationInfo.splitSourceDirs = finalSplits;
            ps.pkg.applicationInfo.splitPublicSourceDirs = finalSplits.clone();
        }
        ps.pkg.baseCodePath = SandboxEnvironment.getBaseApkDir(packageName).getAbsolutePath();
    }

    private static void mkdir(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create " + dir);
        }
    }

    private static void copyApk(File source, File target) throws IOException {
        if (!source.isFile() || source.length() == 0 || target.exists()) {
            throw new IOException("Invalid or duplicate APK: " + source);
        }
        FileUtils.copyFile(source, target);
        if (target.length() != source.length() || !target.setReadOnly()) {
            throw new IOException("Incomplete or writable APK: " + target);
        }
    }
}
