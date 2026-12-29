package com.pcptoolkit.sandbox.mirror.android.net.wifi;

import android.net.wifi.SupplicantState;

import java.net.InetAddress;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.net.wifi.WifiInfo")
public interface WifiInfo {
    @MirrorConstructor
    WifiInfo _new();

    @MirrorField
    String mBSSID();

    @MirrorField
    int mFrequency();

    @MirrorField
    InetAddress mIpAddress();

    @MirrorField
    int mLinkSpeed();

    @MirrorField
    String mMacAddress();

    @MirrorField
    int mNetworkId();

    @MirrorField
    int mRssi();

    @MirrorField
    String mSSID();

    @MirrorField
    SupplicantState mSupplicantState();

    @MirrorField
    Object mWifiSsid();
}
