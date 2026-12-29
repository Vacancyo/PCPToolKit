package com.pcptoolkit.sandbox.mirror.android.hardware.display;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.hardware.display.DisplayManagerGlobal")
public interface DisplayManagerGlobal {
    @MirrorField
    IInterface mDm();

    @MirrorStaticMethod
    Object getInstance();
}
