package com.pcptoolkit.sandbox.mirror.android.nfc;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.nfc.INfcAdapter")
public interface INfcAdapter {
    @MirrorClassName("android.nfc.INfcAdapter$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
