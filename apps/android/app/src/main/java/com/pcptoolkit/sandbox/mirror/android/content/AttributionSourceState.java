package com.pcptoolkit.sandbox.mirror.android.content;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;


@MirrorClassName("android.content.AttributionSourceState")
public interface AttributionSourceState {
    @MirrorField
    String packageName();

    @MirrorField
    int uid();
}
