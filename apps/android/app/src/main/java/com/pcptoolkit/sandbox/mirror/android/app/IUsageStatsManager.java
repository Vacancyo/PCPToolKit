package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.usage.IUsageStatsManager")
public interface IUsageStatsManager {
    @MirrorClassName("android.app.usage.IUsageStatsManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
