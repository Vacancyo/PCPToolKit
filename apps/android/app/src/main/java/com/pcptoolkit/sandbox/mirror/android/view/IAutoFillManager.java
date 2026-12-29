package com.pcptoolkit.sandbox.mirror.android.view;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.view.autofill.IAutoFillManager")
public interface IAutoFillManager {
    @MirrorClassName("android.view.autofill.IAutoFillManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
