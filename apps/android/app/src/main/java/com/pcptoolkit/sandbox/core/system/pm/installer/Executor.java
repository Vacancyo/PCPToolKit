package com.pcptoolkit.sandbox.core.system.pm.installer;

import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;


public interface Executor {
    public static final String TAG = "InstallExecutor";

    int exec(SandboxPackageSettings ps, InstallOption option, int userId);
}
