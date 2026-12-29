package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("mirror.android.content.pm.ILauncherApps")
public interface ILauncherApps {
    @MirrorClassName("android.content.pm.ILauncherApps$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder binder);
    }
}
