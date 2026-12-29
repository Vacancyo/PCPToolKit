package com.pcptoolkit.sandbox.mirror.android.app;

import android.app.PendingIntent;
import android.content.Context;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.Notification")
public interface Notification {
    @MirrorMethod
    void setLatestEventInfo(Context Context0, CharSequence CharSequence1, CharSequence CharSequence2, PendingIntent PendingIntent3);
}
