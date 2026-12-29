package com.pcptoolkit.sandbox.mirror.android.app.servertransaction;

import android.content.Intent;
import android.content.pm.ActivityInfo;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.servertransaction.LaunchActivityItem")
public interface LaunchActivityItem {
    @MirrorField
    ActivityInfo mInfo();

    @MirrorField
    Intent mIntent();
}
