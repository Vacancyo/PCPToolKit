package com.pcptoolkit.sandbox.core.system.pm.installer;

import java.io.File;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class RemoveUserExecutor implements Executor {

    @Override
    public int exec(SandboxPackageSettings ps, InstallOption option, int userId) {
        String pkg = ps.pkg.packageName;
        File[] dirs = {
                SandboxEnvironment.getDataDir(pkg, userId),
                SandboxEnvironment.getDeDataDir(pkg, userId),
                SandboxEnvironment.getExternalDataDir(pkg, userId)
        };
        boolean success = true;
        for (File dir : dirs) {
            FileUtils.deleteDir(dir);
            if (dir.exists()) success = false;
        }
        return success ? 0 : -1;
    }
}
