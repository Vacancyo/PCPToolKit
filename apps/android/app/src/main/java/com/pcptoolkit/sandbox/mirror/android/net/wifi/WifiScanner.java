package com.pcptoolkit.sandbox.mirror.android.net.wifi;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.net.wifi.WifiScanner")
public interface WifiScanner {
    @MirrorStaticField
    String GET_AVAILABLE_CHANNELS_EXTRA();
}
