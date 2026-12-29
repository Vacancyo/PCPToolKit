package com.pcptoolkit.sandbox.mirror.android.app.servertransaction;

import android.os.IBinder;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.servertransaction.ClientTransaction")
public interface ClientTransaction {
    @MirrorField
    List<Object> mActivityCallbacks();

    @MirrorField
    IBinder mActivityToken();

    @MirrorField
    Object mLifecycleStateRequest();
}
