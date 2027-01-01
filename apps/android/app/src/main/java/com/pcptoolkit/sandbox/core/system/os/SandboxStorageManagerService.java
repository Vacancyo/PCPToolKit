package com.pcptoolkit.sandbox.core.system.os;

import android.net.Uri;
import android.os.Process;
import android.os.RemoteException;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.content.Context;

import java.io.File;
import java.util.List;

import com.pcptoolkit.sandbox.mirror.android.os.storage.MirrorStorageManager;
import com.pcptoolkit.sandbox.mirror.android.os.storage.MirrorStorageVolume;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.ISystemService;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.framework.provider.FileProvider;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


public class SandboxStorageManagerService extends ISandboxStorageManagerService.Stub implements ISystemService {
    private static final SandboxStorageManagerService INSTANCE = new SandboxStorageManagerService();

    public static SandboxStorageManagerService get() {
        return INSTANCE;
    }

    public SandboxStorageManagerService() {
    }

    @Override
    public StorageVolume[] getVolumeList(int uid, String packageName, int flags, int userId) throws RemoteException {
        StorageVolume[] storageVolumes = null;
        try {
            if (MirrorStorageManager.get().getVolumeList(0, 0) != null) {
                storageVolumes = MirrorStorageManager.get().getVolumeList(SandboxUserHandle.getUserId(Process.myUid()), 0);
            }
        } catch (Throwable ignored) {
        }

        if (storageVolumes == null) {
            try {
                Context context = SandboxEngine.getContext();
                StorageManager storageManager = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
                if (storageManager != null) {
                    List<StorageVolume> volumes = storageManager.getStorageVolumes();
                    if (volumes != null) {
                        storageVolumes = volumes.toArray(new StorageVolume[0]);
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        if (storageVolumes == null) {
            return new StorageVolume[]{};
        }

        try {
            for (StorageVolume storageVolume : storageVolumes) {
                MirrorStorageVolume.get(storageVolume)._set_mPath(SandboxEnvironment.getExternalUserDir(userId));
                if (BuildCompat.isPie()) {
                    MirrorStorageVolume.get(storageVolume)._set_mInternalPath(SandboxEnvironment.getExternalUserDir(userId));
                }
            }
        } catch (Throwable ignored) {
        }
        return storageVolumes;
    }

    @Override
    public Uri getUriForFile(String file) throws RemoteException {
        return FileProvider.getUriForFile(SandboxEngine.getContext(), ProxyManifest.getProxyFileProvider(), new File(file));
    }

    @Override
    public void systemReady() {

    }
}
