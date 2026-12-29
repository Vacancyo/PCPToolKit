package com.pcptoolkit.sandbox.mirror.android.content;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.content.ClipboardManager")
public interface ClipboardManager {
    @MirrorStaticField
    IInterface sService();

    @MirrorStaticMethod
    IInterface getService();
}
