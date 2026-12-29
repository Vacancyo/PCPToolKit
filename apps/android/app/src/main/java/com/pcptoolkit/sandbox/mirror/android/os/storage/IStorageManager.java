package com.pcptoolkit.sandbox.mirror.android.os.storage;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.storage.IStorageManager")
public interface IStorageManager {
    @MirrorClassName("android.os.storage.IStorageManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
