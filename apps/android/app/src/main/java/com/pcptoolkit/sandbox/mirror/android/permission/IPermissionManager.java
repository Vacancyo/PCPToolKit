package com.pcptoolkit.sandbox.mirror.android.permission;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.permission.IPermissionManager")
public interface IPermissionManager {
    @MirrorClassName("android.permission.IPermissionManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
