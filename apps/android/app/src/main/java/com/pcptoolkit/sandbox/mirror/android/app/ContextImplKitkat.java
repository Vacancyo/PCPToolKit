package com.pcptoolkit.sandbox.mirror.android.app;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.ContextImpl")
public interface ContextImplKitkat {
    @MirrorField
    Object mDisplayAdjustments();

    @MirrorField
    File[] mExternalCacheDirs();

    @MirrorField
    File[] mExternalFilesDirs();

    @MirrorField
    String mOpPackageName();
}
