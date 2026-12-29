package com.pcptoolkit.sandbox.core.system;

import android.os.IBinder;

import java.util.HashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.system.accounts.SandboxAccountManagerService;
import com.pcptoolkit.sandbox.core.system.am.SandboxActivityManagerService;
import com.pcptoolkit.sandbox.core.system.am.SandboxJobManagerService;
import com.pcptoolkit.sandbox.core.system.location.SandboxLocationManagerService;
import com.pcptoolkit.sandbox.core.system.notification.SandboxNotificationManagerService;
import com.pcptoolkit.sandbox.core.system.os.SandboxStorageManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;

import com.pcptoolkit.sandbox.core.system.user.SandboxUserManagerService;


public class ServiceManager {
    private static ServiceManager sServiceManager = null;
    public static final String ACTIVITY_MANAGER = "activity_manager";
    public static final String JOB_MANAGER = "job_manager";
    public static final String PACKAGE_MANAGER = "package_manager";
    public static final String STORAGE_MANAGER = "storage_manager";
    public static final String USER_MANAGER = "user_manager";

    public static final String ACCOUNT_MANAGER = "account_manager";
    public static final String LOCATION_MANAGER = "location_manager";
    public static final String NOTIFICATION_MANAGER = "notification_manager";

    private final Map<String, IBinder> mCaches = new HashMap<>();

    public static ServiceManager get() {
        if (sServiceManager == null) {
            synchronized (ServiceManager.class) {
                if (sServiceManager == null) {
                    sServiceManager = new ServiceManager();
                }
            }
        }
        return sServiceManager;
    }

    public static IBinder getService(String name) {
        return get().getServiceInternal(name);
    }

    private ServiceManager() {
        mCaches.put(ACTIVITY_MANAGER, SandboxActivityManagerService.get());
        mCaches.put(JOB_MANAGER, SandboxJobManagerService.get());
        mCaches.put(PACKAGE_MANAGER, SandboxPackageManagerService.get());
        mCaches.put(STORAGE_MANAGER, SandboxStorageManagerService.get());
        mCaches.put(USER_MANAGER, SandboxUserManagerService.get());

        mCaches.put(ACCOUNT_MANAGER, SandboxAccountManagerService.get());
        mCaches.put(LOCATION_MANAGER, SandboxLocationManagerService.get());
        mCaches.put(NOTIFICATION_MANAGER, SandboxNotificationManagerService.get());
    }

    public IBinder getServiceInternal(String name) {
        return mCaches.get(name);
    }

    public static void initServiceClients() {
        SandboxEngine.get().getService(ACTIVITY_MANAGER);
        SandboxEngine.get().getService(JOB_MANAGER);
        SandboxEngine.get().getService(PACKAGE_MANAGER);
        SandboxEngine.get().getService(STORAGE_MANAGER);
        SandboxEngine.get().getService(USER_MANAGER);

        SandboxEngine.get().getService(ACCOUNT_MANAGER);
        SandboxEngine.get().getService(LOCATION_MANAGER);
        SandboxEngine.get().getService(NOTIFICATION_MANAGER);
    }
}
