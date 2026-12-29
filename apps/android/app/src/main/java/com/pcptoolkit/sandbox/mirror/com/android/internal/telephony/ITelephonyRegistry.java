package com.pcptoolkit.sandbox.mirror.com.android.internal.telephony;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.telephony.ITelephonyRegistry")
public interface ITelephonyRegistry {
    @MirrorClassName("com.android.internal.telephony.ITelephonyRegistry$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
