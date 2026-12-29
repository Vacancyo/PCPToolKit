package com.pcptoolkit.sandbox.mirror.android.view;

import android.graphics.Bitmap;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.view.SurfaceControl")
public interface SurfaceControl {
    @MirrorStaticMethod
    Bitmap screnshot(int int0, int int1);
}
