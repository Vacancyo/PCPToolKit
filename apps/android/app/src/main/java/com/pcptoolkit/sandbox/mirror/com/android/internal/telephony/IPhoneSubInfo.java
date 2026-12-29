package com.pcptoolkit.sandbox.mirror.com.android.internal.telephony;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.telephony.IPhoneSubInfo")
public interface IPhoneSubInfo {
    @MirrorClassName("com.android.internal.telephony.IPhoneSubInfo$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
