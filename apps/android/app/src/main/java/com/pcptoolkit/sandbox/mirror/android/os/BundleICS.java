package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.Parcel;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.os.Bundle")
public interface BundleICS {
    @MirrorField
    Parcel mParcelledData();
}
