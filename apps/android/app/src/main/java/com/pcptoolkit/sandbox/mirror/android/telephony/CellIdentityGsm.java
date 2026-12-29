package com.pcptoolkit.sandbox.mirror.android.telephony;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.telephony.CellIdentityGsm")
public interface CellIdentityGsm {
    @MirrorConstructor
    CellIdentityGsm _new();

    @MirrorField
    int mCid();

    @MirrorField
    int mLac();

    @MirrorField
    int mMcc();

    @MirrorField
    int mMnc();
}
