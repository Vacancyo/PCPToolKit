package com.pcptoolkit.sandbox.mirror.android.app;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.NotificationChannelGroup")
public interface NotificationChannelGroup {
    @MirrorField
    List<android.app.NotificationChannel> mChannels();

    @MirrorField
    String mId();
}
