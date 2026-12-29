package com.pcptoolkit.sandbox.mirror.com.android.internal.app;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.app.IAppOpsService")
public interface IAppOpsService {
    @MirrorClassName("com.android.internal.app.IAppOpsService$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
