package com.pcptoolkit.sandbox.mirror.android.util;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.util.Singleton")
public interface Singleton {
    @MirrorField
    Object mInstance();

    @MirrorMethod
    Object get();
}
