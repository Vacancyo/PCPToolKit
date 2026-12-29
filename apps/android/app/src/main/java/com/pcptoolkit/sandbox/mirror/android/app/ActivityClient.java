package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;


@MirrorClassName("android.app.ActivityClient")
public interface ActivityClient {
    @MirrorField
    Object INTERFACE_SINGLETON();

    @MirrorStaticMethod
    Object getInstance();

    @MirrorStaticMethod
    Object getActivityClientController();

    @MirrorStaticMethod
    Object setActivityClientController(Object iInterface);

    @MirrorClassName("android.app.ActivityClient$ActivityClientControllerSingleton")
    interface ActivityClientControllerSingleton {
        @MirrorField
        IInterface mKnownInstance();
    }
}
