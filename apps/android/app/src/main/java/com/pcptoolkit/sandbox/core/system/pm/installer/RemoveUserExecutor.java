package com.pcptoolkit.sandbox.core.system.pm.installer;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class RemoveUserExecutor implements Executor {

    @Override
    public int exec(SandboxPackageSettings ps, InstallOption option, int userId) {
        String packageName = ps.pkg.packageName;
        
        FileUtils.deleteDir(SandboxEnvironment.getDataDir(packageName, userId));
        FileUtils.deleteDir(SandboxEnvironment.getDeDataDir(packageName, userId));
        FileUtils.deleteDir(SandboxEnvironment.getExternalDataDir(packageName, userId));
        return 0;
    }
}
