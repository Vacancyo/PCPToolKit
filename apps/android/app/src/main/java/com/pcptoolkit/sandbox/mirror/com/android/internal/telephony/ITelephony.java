package com.pcptoolkit.sandbox.mirror.com.android.internal.telephony;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.telephony.ITelephony")
public interface ITelephony {
    @MirrorClassName("com.android.internal.telephony.ITelephony$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
