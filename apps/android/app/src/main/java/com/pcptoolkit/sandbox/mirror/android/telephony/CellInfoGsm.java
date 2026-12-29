package com.pcptoolkit.sandbox.mirror.android.telephony;

import android.telephony.CellIdentityGsm;
import android.telephony.CellSignalStrengthGsm;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.CellInfoGsm")
public interface CellInfoGsm {
    @MirrorConstructor
    CellInfoGsm _new();

    @MirrorField
    CellIdentityGsm mCellIdentityGsm();

    @MirrorField
    CellSignalStrengthGsm mCellSignalStrengthGsm();
}
