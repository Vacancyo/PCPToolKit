package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.IApplicationThread")
public interface IApplicationThread {
    @MirrorMethod
    void scheduleBindService(IBinder IBinder0, Intent Intent1, boolean boolean2);

    @MirrorMethod
    void scheduleCreateService(IBinder IBinder0, ServiceInfo ServiceInfo1);

    @MirrorMethod
    void scheduleNewIntent(List List0, IBinder IBinder1);

    @MirrorMethod
    void scheduleServiceArgs(IBinder IBinder0, int int1, int int2, Intent Intent3);

    @MirrorMethod
    void scheduleStopService(IBinder IBinder0);

    @MirrorMethod
    void scheduleUnbindService(IBinder IBinder0, Intent Intent1);
}
