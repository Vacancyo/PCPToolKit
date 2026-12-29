package com.pcptoolkit.sandbox.mirror.com.android.internal.telephony;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.telephony.ISms")
public interface ISms {
    @MirrorClassName("com.android.internal.telephony.ISms$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
