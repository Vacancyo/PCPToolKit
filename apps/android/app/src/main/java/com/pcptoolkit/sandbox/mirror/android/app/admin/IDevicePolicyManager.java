package com.pcptoolkit.sandbox.mirror.android.app.admin;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.admin.IDevicePolicyManager")
public interface IDevicePolicyManager {
    @MirrorClassName("android.app.admin.IDevicePolicyManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
