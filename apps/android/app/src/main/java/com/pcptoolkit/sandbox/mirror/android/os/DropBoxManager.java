package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.os.DropBoxManager")
public interface DropBoxManager {
    @MirrorField
    IInterface mService();
}
