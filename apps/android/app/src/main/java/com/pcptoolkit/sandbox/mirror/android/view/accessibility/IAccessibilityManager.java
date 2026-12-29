package com.pcptoolkit.sandbox.mirror.android.view.accessibility;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.view.accessibility.IAccessibilityManager")
public interface IAccessibilityManager {
    @MirrorClassName("android.view.accessibility.IAccessibilityManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
