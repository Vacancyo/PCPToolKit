package com.pcptoolkit.sandbox.mirror.android.net.wifi;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.net.wifi.WifiManager")
public interface WifiManager {
    @MirrorStaticField
    IInterface sService();

    @MirrorField
    IInterface mService();
}
