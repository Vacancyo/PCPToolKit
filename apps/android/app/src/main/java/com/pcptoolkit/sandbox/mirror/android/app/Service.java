package com.pcptoolkit.sandbox.mirror.android.app;


import android.app.ActivityThread;
import android.app.Application;
import android.content.Context;
import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClass;

@MirrorClassName("android.app.Service")
public interface Service {
    @MirrorMethod
    void attach(Context context,
                @MirrorParamClass(ActivityThread.class) Object thread, String className, IBinder token,
                Application application, Object activityManager);
}
