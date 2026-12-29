package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.INetworkManagementService")
public interface INetworkManagementService {
    @MirrorClassName("android.os.INetworkManagementService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
