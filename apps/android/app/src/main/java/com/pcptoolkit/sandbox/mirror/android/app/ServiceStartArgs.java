package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.Intent;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.ServiceStartArgs")
public interface ServiceStartArgs {
    @MirrorConstructor
    ServiceStartArgs _new(boolean boolean0, int int1, int int2, Intent Intent3);

    @MirrorField
    Intent args();

    @MirrorField
    int flags();

    @MirrorField
    int startId();

    @MirrorField
    boolean taskRemoved();
}
