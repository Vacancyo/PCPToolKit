package com.pcptoolkit.sandbox.mirror.android.content;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.content.ClipboardManager")
public interface ClipboardManagerOreo {
    @MirrorStaticField
    IInterface sService();

    @MirrorField
    IInterface mService();
}
