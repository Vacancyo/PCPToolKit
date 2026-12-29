package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;


@MirrorClassName("android.os.IVibratorManagerService")
public interface IVibratorManagerService {

    @MirrorClassName("android.os.IVibratorManagerService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
