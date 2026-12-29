package com.pcptoolkit.sandbox.mirror.android.content.res;

import android.content.pm.ApplicationInfo;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.content.res.CompatibilityInfo")
public interface CompatibilityInfo {
    @MirrorConstructor
    CompatibilityInfo _new(ApplicationInfo ApplicationInfo0, int int1, int int2, boolean boolean3);

    @MirrorConstructor
    CompatibilityInfo _new(ApplicationInfo ApplicationInfo0, int int1, int int2, boolean boolean3, int int4);

    @MirrorStaticField
    Object DEFAULT_COMPATIBILITY_INFO();
}
