package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.ComponentName;
import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.IServiceConnection")
public interface IServiceConnectionO {
    @MirrorMethod
    void connected(ComponentName ComponentName0, IBinder IBinder1, boolean boolean2);
}
