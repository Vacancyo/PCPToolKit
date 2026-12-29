package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.IApplicationThread")
public interface IApplicationThreadOreo {
    @MirrorMethod
    void scheduleServiceArgs();

    @MirrorClassName("android.app.IApplicationThread$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
