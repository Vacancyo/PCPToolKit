package com.pcptoolkit.sandbox.mirror.android.telephony;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.CellSignalStrengthGsm")
public interface CellSignalStrengthGsm {
    @MirrorConstructor
    CellSignalStrengthGsm _new();

    @MirrorField
    int mBitErrorRate();

    @MirrorField
    int mSignalStrength();
}
