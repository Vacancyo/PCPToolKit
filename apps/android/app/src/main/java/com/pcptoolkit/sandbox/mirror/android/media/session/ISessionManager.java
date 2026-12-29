package com.pcptoolkit.sandbox.mirror.android.media.session;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.media.session.ISessionManager")
public interface ISessionManager {
    @MirrorClassName("android.media.session.ISessionManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
