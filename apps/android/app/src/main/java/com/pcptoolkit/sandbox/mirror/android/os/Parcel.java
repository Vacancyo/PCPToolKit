package com.pcptoolkit.sandbox.mirror.android.os;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.os.Parcel")
public interface Parcel {
    @MirrorStaticField
    int VAL_PARCELABLE();

    @MirrorStaticField
    int VAL_PARCELABLEARRAY();
}
