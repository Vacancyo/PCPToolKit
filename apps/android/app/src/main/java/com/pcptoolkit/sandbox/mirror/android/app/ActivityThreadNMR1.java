package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IBinder;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.ActivityThread")
public interface ActivityThreadNMR1 {
    @MirrorMethod
    void performNewIntents(IBinder IBinder0, List List1, boolean boolean2);
}
