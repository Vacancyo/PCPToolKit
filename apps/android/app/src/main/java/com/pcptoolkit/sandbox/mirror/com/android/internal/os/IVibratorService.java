package com.pcptoolkit.sandbox.mirror.com.android.internal.os;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.IVibratorService")
public interface IVibratorService {
    @MirrorClassName("android.os.IVibratorService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
