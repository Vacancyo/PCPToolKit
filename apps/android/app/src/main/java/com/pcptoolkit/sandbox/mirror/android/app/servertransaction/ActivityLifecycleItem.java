package com.pcptoolkit.sandbox.mirror.android.app.servertransaction;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.servertransaction.ActivityLifecycleItem")
public interface ActivityLifecycleItem {
    @MirrorMethod
    Integer getTargetState();
}
