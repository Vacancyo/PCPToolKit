package com.pcptoolkit.sandbox.mirror.com.android.internal.view.inputmethod;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.view.inputmethod.InputMethodManager")
public interface InputMethodManager {
    @MirrorField
    IInterface mService();
}
