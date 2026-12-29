package com.pcptoolkit.sandbox.mirror.android.net.wifi;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.net.wifi.IWifiManager")
public interface IWifiManager {
    @MirrorClassName("android.net.wifi.IWifiManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
