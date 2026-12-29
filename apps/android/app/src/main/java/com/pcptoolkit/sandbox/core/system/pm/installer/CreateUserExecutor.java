package com.pcptoolkit.sandbox.core.system.pm.installer;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class CreateUserExecutor implements Executor {

    @Override
    public int exec(SandboxPackageSettings ps, InstallOption option, int userId) {
        String packageName = ps.pkg.packageName;
        FileUtils.deleteDir(SandboxEnvironment.getDataLibDir(packageName, userId));

        
        FileUtils.mkdirs(SandboxEnvironment.getDataDir(packageName, userId));
        FileUtils.mkdirs(SandboxEnvironment.getDataCacheDir(packageName, userId));
        FileUtils.mkdirs(SandboxEnvironment.getDataFilesDir(packageName, userId));
        FileUtils.mkdirs(SandboxEnvironment.getDataDatabasesDir(packageName, userId));
        FileUtils.mkdirs(SandboxEnvironment.getDeDataDir(packageName, userId));








        return 0;
    }
}
