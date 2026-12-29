package com.pcptoolkit.sandbox.core.system.pm.installer;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;


public class RemoveAppExecutor implements Executor {
    @Override
    public int exec(SandboxPackageSettings ps, InstallOption option, int userId) {
        FileUtils.deleteDir(SandboxEnvironment.getAppDir(ps.pkg.packageName));
        return 0;
    }
}
