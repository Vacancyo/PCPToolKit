// ISandboxStorageManagerService.aidl
package com.pcptoolkit.sandbox.core.system.os;

import android.os.storage.StorageVolume;
import java.lang.String;
import android.net.Uri;

// Declare any non-default types here with import statements

interface ISandboxStorageManagerService {
      StorageVolume[] getVolumeList(int uid, String packageName, int flags, int userId);
      Uri getUriForFile(String file);
}
