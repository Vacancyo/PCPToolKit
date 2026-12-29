package com.pcptoolkit.sandbox.mirror.android.app;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.ContextImpl")
public interface ContextImplICS {
    @MirrorField
    File mExternalCacheDir();

    @MirrorField
    File mExternalFilesDir();
}
