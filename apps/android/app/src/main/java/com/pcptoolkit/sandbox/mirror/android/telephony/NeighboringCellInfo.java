package com.pcptoolkit.sandbox.mirror.android.telephony;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.NeighboringCellInfo")
public interface NeighboringCellInfo {
    @MirrorField
    int mCid();

    @MirrorField
    int mLac();

    @MirrorField
    int mRssi();
}
