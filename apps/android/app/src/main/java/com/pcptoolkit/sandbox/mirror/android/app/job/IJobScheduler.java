package com.pcptoolkit.sandbox.mirror.android.app.job;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.job.IJobScheduler")
public interface IJobScheduler {
    @MirrorClassName("android.app.job.IJobScheduler$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
