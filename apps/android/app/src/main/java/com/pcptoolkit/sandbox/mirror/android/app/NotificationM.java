package com.pcptoolkit.sandbox.mirror.android.app;

import android.graphics.drawable.Icon;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.Notification")
public interface NotificationM {
    @MirrorField
    Icon mLargeIcon();

    @MirrorField
    Icon mSmallIcon();
}
