package com.pcptoolkit.sandbox.mirror.android.service.notification;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.service.notification.StatusBarNotification")
public interface StatusBarNotification {
    @MirrorField
    Integer id();

    @MirrorField
    String opPkg();

    @MirrorField
    String pkg();

    @MirrorField
    String tag();
}
