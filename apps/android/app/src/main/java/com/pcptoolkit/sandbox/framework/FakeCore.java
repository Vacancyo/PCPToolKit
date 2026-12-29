package com.pcptoolkit.sandbox.framework;

import com.pcptoolkit.sandbox.nativebridge.ReflectCore;


public class FakeCore {
    public static void init() {
        ReflectCore.set(android.app.ActivityThread.class);
    }
}
