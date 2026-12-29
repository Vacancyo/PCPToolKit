package com.pcptoolkit.sandbox.mirror.android.view;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.view.IGraphicsStats")
public interface IGraphicsStats {
    @MirrorClassName("android.view.IGraphicsStats$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
