package com.pcptoolkit.sandbox.mirror.com.android.internal.policy;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("com.android.internal.policy.PhoneWindow$WindowManagerHolder")
public interface PhoneWindow {
    @MirrorStaticField
    IInterface sWindowManager();
}
