package com.pcptoolkit.sandbox.mirror.android.renderscript;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.renderscript.RenderScriptCacheDir")
public interface RenderScriptCacheDir {
    @MirrorStaticMethod
    void setupDiskCache(File File0);
}
