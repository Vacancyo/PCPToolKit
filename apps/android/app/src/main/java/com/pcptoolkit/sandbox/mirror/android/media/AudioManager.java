package com.pcptoolkit.sandbox.mirror.android.media;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.media.AudioManager")
public interface AudioManager {
    @MirrorStaticField
    IInterface sService();

    @MirrorStaticMethod
    void getService();
}
