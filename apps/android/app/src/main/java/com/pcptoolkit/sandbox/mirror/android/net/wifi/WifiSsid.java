package com.pcptoolkit.sandbox.mirror.android.net.wifi;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.net.wifi.WifiSsid")
public interface WifiSsid {
    @MirrorStaticMethod
    Object createFromAsciiEncoded(String asciiEncoded);
}
