package com.pcptoolkit.sandbox.mirror.android.accounts;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.accounts.IAccountManager")
public interface IAccountManager {
    @MirrorClassName("android.accounts.IAccountManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
