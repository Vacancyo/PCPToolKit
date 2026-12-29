package com.pcptoolkit.sandbox.core.system.pm.installer;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class CreatePackageExecutor implements Executor {

    @Override
    public int exec(SandboxPackageSettings ps, InstallOption option, int userId) {
        FileUtils.deleteDir(SandboxEnvironment.getAppDir(ps.pkg.packageName));

        
        FileUtils.mkdirs(SandboxEnvironment.getAppDir(ps.pkg.packageName));
        FileUtils.mkdirs(SandboxEnvironment.getAppLibDir(ps.pkg.packageName));
        return 0;
    }
}
