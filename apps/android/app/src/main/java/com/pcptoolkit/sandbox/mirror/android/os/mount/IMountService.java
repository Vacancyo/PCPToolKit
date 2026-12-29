package com.pcptoolkit.sandbox.mirror.android.os.mount;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.storage.IMountService")
public interface IMountService {
    @MirrorClassName("android.os.storage.IMountService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
