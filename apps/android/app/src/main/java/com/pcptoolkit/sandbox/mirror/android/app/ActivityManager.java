package com.pcptoolkit.sandbox.mirror.android.app;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.app.ActivityManager")
public interface ActivityManager {
    @MirrorStaticField
    int START_INTENT_NOT_RESOLVED();

    @MirrorStaticField
    int START_NOT_CURRENT_USER_ACTIVITY();

    @MirrorStaticField
    int START_SUCCESS();

    @MirrorStaticField
    int START_TASK_TO_FRONT();
}
