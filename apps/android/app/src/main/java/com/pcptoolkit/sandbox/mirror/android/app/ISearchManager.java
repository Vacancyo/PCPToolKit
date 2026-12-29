package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.ISearchManager")
public interface ISearchManager {
    @MirrorClassName("android.app.ISearchManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
