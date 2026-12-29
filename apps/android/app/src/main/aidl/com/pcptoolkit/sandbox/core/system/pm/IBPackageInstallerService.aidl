// IBPackageInstallerService.aidl
package com.pcptoolkit.sandbox.core.system.pm;

import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;

// Declare any non-default types here with import statements

interface IBPackageInstallerService {
    int installPackageAsUser(in SandboxPackageSettings ps, int userId);
    int uninstallPackageAsUser(in SandboxPackageSettings ps, boolean removeApp, int userId);
    int clearPackage(in SandboxPackageSettings ps, int userId);
    int updatePackage(in SandboxPackageSettings ps);
}
