package com.pcptoolkit.sandbox.mirror.android.app;

import android.app.Notification;
import android.content.Context;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.Notification")
public interface NotificationL {
    @MirrorClassName("android.app.Notification$Builder")
    interface Builder {
        @MirrorStaticMethod
        Notification rebuild(Context Context0, Notification Notification1);
    }
}
