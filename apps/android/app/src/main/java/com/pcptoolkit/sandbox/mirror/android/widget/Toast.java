package com.pcptoolkit.sandbox.mirror.android.widget;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.widget.Toast")
public interface Toast {
    @MirrorStaticField
    IInterface sService();
}
