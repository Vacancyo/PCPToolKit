package com.pcptoolkit.sandbox.mirror.android.content;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.content.IRestrictionsManager")
public interface IRestrictionsManager {
    @MirrorClassName("android.content.IRestrictionsManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
