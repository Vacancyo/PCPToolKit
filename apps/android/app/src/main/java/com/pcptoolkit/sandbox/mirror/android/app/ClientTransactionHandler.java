package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.ClientTransactionHandler")
public interface ClientTransactionHandler {
    @MirrorMethod
    Object getActivityClient(IBinder IBinder0);
}
