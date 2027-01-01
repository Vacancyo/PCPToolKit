package com.pcptoolkit.sandbox.core.system.pm;

import java.io.File;
import java.io.IOException;

import com.pcptoolkit.sandbox.core.system.pm.installer.CopyExecutor;
import com.pcptoolkit.sandbox.core.system.pm.installer.CreateUserExecutor;
import com.pcptoolkit.sandbox.core.system.pm.installer.RemoveUserExecutor;

/** File operations only; the package manager owns locking, publication and recovery. */
final class SandboxPackageInstallerService {
    private SandboxPackageInstallerService() {}

    static void preparePackage(SandboxPackageSettings ps, File stage) throws Exception {
        new CopyExecutor().prepare(ps, stage);
    }

    static void prepareUser(SandboxPackageSettings ps, int userId) throws IOException {
        if (new CreateUserExecutor().exec(ps, ps.installOption, userId) != 0) {
            throw new IOException("Cannot create package user directories");
        }
    }

    static boolean removeUser(SandboxPackageSettings ps, int userId) {
        return new RemoveUserExecutor().exec(ps, ps.installOption, userId) == 0;
    }

    static boolean clearPackage(SandboxPackageSettings ps, int userId) {
        return removeUser(ps, userId)
                && new CreateUserExecutor().exec(ps, ps.installOption, userId) == 0;
    }
}
