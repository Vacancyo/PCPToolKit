package com.pcptoolkit.sandbox.mirror.android.os.storage;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.os.storage.StorageVolume")
public interface StorageVolume {
    @MirrorField
    File mInternalPath();

    @MirrorField
    File mPath();
}
