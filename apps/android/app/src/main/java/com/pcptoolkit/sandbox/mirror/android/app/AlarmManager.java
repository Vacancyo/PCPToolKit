package com.pcptoolkit.sandbox.mirror.android.app;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.AlarmManager")
public interface AlarmManager {
    @MirrorField
    IInterface mService();

    @MirrorField
    int mTargetSdkVersion();
}
