package com.pcptoolkit.sandbox.framework.client;

import android.net.Uri;
import android.os.RemoteException;
import android.os.storage.StorageVolume;

import com.pcptoolkit.sandbox.core.system.ServiceManager;
import com.pcptoolkit.sandbox.core.system.os.ISandboxStorageManagerService;


public class SandboxStorageManager extends SandboxServiceClient<ISandboxStorageManagerService> {
    private static final SandboxStorageManager INSTANCE = new SandboxStorageManager();

    public static SandboxStorageManager get() {
        return INSTANCE;
    }

    @Override
    protected String getServiceName() {
        return ServiceManager.STORAGE_MANAGER;
    }

    public StorageVolume[] getVolumeList(int uid, String packageName, int flags, int userId) {
        try {
            ISandboxStorageManagerService service = getService();
            if (service == null) {
                return new StorageVolume[]{};
            }
            return service.getVolumeList(uid, packageName, flags, userId);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return new StorageVolume[]{};
    }

    public Uri getUriForFile(String file) {
        try {
            return getService().getUriForFile(file);
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }
}
