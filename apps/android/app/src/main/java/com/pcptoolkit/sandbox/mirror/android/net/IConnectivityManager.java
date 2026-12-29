package com.pcptoolkit.sandbox.mirror.android.net;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.net.IConnectivityManager")
public interface IConnectivityManager {
    @MirrorClassName("android.net.IConnectivityManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
