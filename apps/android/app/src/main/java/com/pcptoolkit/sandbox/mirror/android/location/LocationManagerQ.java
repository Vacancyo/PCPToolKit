package com.pcptoolkit.sandbox.mirror.android.location;

import android.util.ArrayMap;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.location.LocationManager")
public interface LocationManagerQ {
    @MirrorField
    ArrayMap mGnssNmeaListeners();

    @MirrorField
    ArrayMap mGnssStatusListeners();

    @MirrorField
    ArrayMap mGpsNmeaListeners();

    @MirrorField
    ArrayMap mGpsStatusListeners();

    @MirrorField
    ArrayMap mListeners();
}
