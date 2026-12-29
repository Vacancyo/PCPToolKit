package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.Handler.Callback;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.os.Handler")
public interface Handler {
    @MirrorField
    Callback mCallback();
}
