package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.Intent;
import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.IActivityManager")
public interface IActivityManagerL {
    @MirrorMethod
    Boolean finishActivity(IBinder IBinder0, int int1, Intent Intent2, boolean boolean3);
}
