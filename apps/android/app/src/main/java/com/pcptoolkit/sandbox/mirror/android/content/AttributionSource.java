package com.pcptoolkit.sandbox.mirror.android.content;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;


@MirrorClassName("android.content.AttributionSource")
public interface AttributionSource {
    @MirrorField
    Object mAttributionSourceState();

    @MirrorMethod
    Object getNext();
}
