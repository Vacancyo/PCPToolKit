package com.pcptoolkit.sandbox.mirror.android.telephony;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.CellSignalStrengthCdma")
public interface CellSignalStrengthCdma {
    @MirrorConstructor
    CellSignalStrengthCdma _new();

    @MirrorField
    int mCdmaDbm();

    @MirrorField
    int mCdmaEcio();

    @MirrorField
    int mEvdoDbm();

    @MirrorField
    int mEvdoEcio();

    @MirrorField
    int mEvdoSnr();
}
