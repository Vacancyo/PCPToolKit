package com.pcptoolkit.sandbox.mirror.android.content.pm;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.content.pm.PackageManager")
public interface PackageManager {
    @MirrorStaticMethod
    void disableApplicationInfoCache();
}
