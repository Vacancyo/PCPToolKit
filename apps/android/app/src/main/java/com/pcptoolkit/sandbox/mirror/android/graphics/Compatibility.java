package com.pcptoolkit.sandbox.mirror.android.graphics;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;


@MirrorClassName("android.graphics.Compatibility")
public interface Compatibility {
    @MirrorStaticMethod
    void setTargetSdkVersion(int targetSdkVersion);
}
