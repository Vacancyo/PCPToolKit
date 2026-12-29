package com.pcptoolkit.sandbox.mirror.android.app;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.ActivityTaskManager")
public interface ActivityTaskManager {

    @MirrorStaticMethod
    Object getService();

    @MirrorStaticField
    Object IActivityTaskManagerSingleton();
}
