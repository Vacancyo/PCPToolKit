package com.pcptoolkit.sandbox.mirror.android.view;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.view.ThreadedRenderer")
public interface ThreadedRenderer {
    @MirrorStaticMethod
    void setupDiskCache(File File0);
}
