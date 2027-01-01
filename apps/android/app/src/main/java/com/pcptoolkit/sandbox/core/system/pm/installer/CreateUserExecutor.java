package com.pcptoolkit.sandbox.core.system.pm.installer;

import java.io.File;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;

public class CreateUserExecutor implements Executor {
    @Override
    public int exec(SandboxPackageSettings ps, InstallOption option, int userId) {
        String pkg = ps.pkg.packageName;
        File[] dirs = {
                SandboxEnvironment.getDataDir(pkg, userId),
                SandboxEnvironment.getDataCacheDir(pkg, userId),
                SandboxEnvironment.getDataFilesDir(pkg, userId),
                SandboxEnvironment.getDataDatabasesDir(pkg, userId),
                SandboxEnvironment.getDeDataDir(pkg, userId)
        };
        for (File dir : dirs) {
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return -1;
        }
        return 0;
    }
}
