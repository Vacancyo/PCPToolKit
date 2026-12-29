package com.pcptoolkit.sandbox.mirror.android.os.storage;

import android.os.storage.StorageVolume;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.storage.StorageManager")
public interface StorageManager {
    @MirrorStaticMethod
    StorageVolume[] getVolumeList(int int0, int int1);
}
