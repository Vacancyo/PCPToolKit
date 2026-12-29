package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.ActivityManagerNative")
public interface ActivityManagerNative {
    @MirrorStaticField
    Object gDefault();

    @MirrorStaticMethod
    IInterface getDefault();
}
