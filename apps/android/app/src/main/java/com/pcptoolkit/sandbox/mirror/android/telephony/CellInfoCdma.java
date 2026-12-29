package com.pcptoolkit.sandbox.mirror.android.telephony;

import android.telephony.CellIdentityCdma;
import android.telephony.CellSignalStrengthCdma;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.CellInfoCdma")
public interface CellInfoCdma {
    @MirrorConstructor
    CellInfoCdma _new();

    @MirrorField
    CellIdentityCdma mCellIdentityCdma();

    @MirrorField
    CellSignalStrengthCdma mCellSignalStrengthCdma();
}
