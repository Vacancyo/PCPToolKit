package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;

@MirrorClassName("android.app.PendingIntent")
public interface PendingIntentO {
    @MirrorConstructor
    PendingIntentO _new(IBinder IBinder0, Object Object1);
}
