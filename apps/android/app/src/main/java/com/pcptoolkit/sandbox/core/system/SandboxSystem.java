package com.pcptoolkit.sandbox.core.system;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.env.AppSystemEnv;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.accounts.SandboxAccountManagerService;
import com.pcptoolkit.sandbox.core.system.am.SandboxActivityManagerService;
import com.pcptoolkit.sandbox.core.system.am.SandboxJobManagerService;
import com.pcptoolkit.sandbox.core.system.location.SandboxLocationManagerService;
import com.pcptoolkit.sandbox.core.system.notification.SandboxNotificationManagerService;
import com.pcptoolkit.sandbox.core.system.os.SandboxStorageManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageInstallerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;

import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserManagerService;
import com.pcptoolkit.sandbox.entity.pm.InstallOption;
import com.pcptoolkit.sandbox.utils.FileUtils;

import com.pcptoolkit.sandbox.core.system.JarManager;


public class SandboxSystem {
    private static SandboxSystem sSandboxSystem;
    private final List<ISystemService> mServices = new ArrayList<>();
    private final static AtomicBoolean isStartup = new AtomicBoolean(false);

    public static SandboxSystem getSystem() {
        if (sSandboxSystem == null) {
            synchronized (SandboxSystem.class) {
                if (sSandboxSystem == null) {
                    sSandboxSystem = new SandboxSystem();
                }
            }
        }
        return sSandboxSystem;
    }

    public void startup() {
        if (isStartup.getAndSet(true))
            return;
        SandboxEnvironment.load();

        mServices.add(SandboxPackageManagerService.get());
        mServices.add(SandboxUserManagerService.get());
        mServices.add(SandboxActivityManagerService.get());
        mServices.add(SandboxJobManagerService.get());
        mServices.add(SandboxStorageManagerService.get());
        mServices.add(SandboxPackageInstallerService.get());

        mServices.add(SandboxProcessManagerService.get());
        mServices.add(SandboxAccountManagerService.get());
        mServices.add(SandboxLocationManagerService.get());
        mServices.add(SandboxNotificationManagerService.get());

        for (ISystemService service : mServices) {
            service.systemReady();
        }

        List<String> preInstallPackages = AppSystemEnv.getPreInstallPackages();
        for (String preInstallPackage : preInstallPackages) {
            try {
                if (!SandboxPackageManagerService.get().isInstalled(preInstallPackage, SandboxUserHandle.USER_ALL)) {
                    PackageInfo packageInfo = SandboxEngine.getPackageManager().getPackageInfo(preInstallPackage, 0);
                    SandboxPackageManagerService.get().installPackageAsUser(packageInfo.applicationInfo.sourceDir, InstallOption.installBySystem(), SandboxUserHandle.USER_ALL);
                }
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        
        JarManager.getInstance().initializeAsync();
        
        
     
    }
}
