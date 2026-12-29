package com.pcptoolkit.sandbox.mirror.android.content;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.content.ContentResolver")
public interface ContentResolver {
    @MirrorStaticField
    IInterface sContentService();

    @MirrorField
    String mPackageName();
}
