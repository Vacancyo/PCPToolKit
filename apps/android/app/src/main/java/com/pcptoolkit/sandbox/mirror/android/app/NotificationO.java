package com.pcptoolkit.sandbox.mirror.android.app;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.Notification")
public interface NotificationO {
    @MirrorField
    String mChannelId();

    @MirrorField
    String mGroupKey();
}
