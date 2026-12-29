package com.pcptoolkit.sandbox.mirror.android.media;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.media.IMediaRouterService")
public interface IMediaRouterService {
    @MirrorClassName("android.media.IMediaRouterService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
