package com.pcptoolkit.sandbox.mirror.android.net;

import android.net.NetworkInfo.DetailedState;
import android.net.NetworkInfo.State;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.net.NetworkInfo")
public interface NetworkInfo {
    @MirrorConstructor
    NetworkInfo _new(int int0, int int1, String String2, String String3);

    @MirrorConstructor
    NetworkInfo _new(int int0);

    @MirrorField
    DetailedState mDetailedState();

    @MirrorField
    boolean mIsAvailable();

    @MirrorField
    int mNetworkType();

    @MirrorField
    State mState();

    @MirrorField
    String mTypeName();
}
