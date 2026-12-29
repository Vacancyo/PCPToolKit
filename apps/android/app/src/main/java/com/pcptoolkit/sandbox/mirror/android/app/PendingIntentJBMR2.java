package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.Intent;
import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.PendingIntent")
public interface PendingIntentJBMR2 {
    @MirrorConstructor
    PendingIntentJBMR2 _new(IBinder IBinder0);

    @MirrorMethod
    Intent getIntent();
}
