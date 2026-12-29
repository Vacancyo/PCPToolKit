package com.pcptoolkit.sandbox.mirror.android.view;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.view.DisplayAdjustments")
public interface DisplayAdjustments {
    @MirrorMethod
    void setCompatibilityInfo();
}
