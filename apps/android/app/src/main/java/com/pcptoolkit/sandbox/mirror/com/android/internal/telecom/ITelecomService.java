package com.pcptoolkit.sandbox.mirror.com.android.internal.telecom;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.telecom.ITelecomService")
public interface ITelecomService {
    @MirrorClassName("com.android.internal.telecom.ITelecomService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
