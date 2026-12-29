package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.os.Bundle")
public interface Bundle {
    @MirrorMethod
    IBinder getIBinder(String String0);

    @MirrorMethod
    void putIBinder(String String0, IBinder IBinder1);
}
