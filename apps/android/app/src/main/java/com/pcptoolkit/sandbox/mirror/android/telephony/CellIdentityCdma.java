package com.pcptoolkit.sandbox.mirror.android.telephony;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.CellIdentityCdma")
public interface CellIdentityCdma {
    @MirrorConstructor
    CellIdentityCdma _new();

    @MirrorField
    int mBasestationId();

    @MirrorField
    int mNetworkId();

    @MirrorField
    int mSystemId();
}
