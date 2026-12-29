package com.pcptoolkit.sandbox.mirror.android.view;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.view.WindowManagerGlobal")
public interface WindowManagerGlobal {
    @MirrorStaticField
    int ADD_PERMISSION_DENIED();

    @MirrorStaticField
    IInterface sWindowManagerService();
}
