package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.Activity")
public interface Activity {
    @MirrorField
    ActivityInfo mActivityInfo();

    @MirrorField
    String mEmbeddedID();

    @MirrorField
    boolean mFinished();

    @MirrorField
    android.app.Activity mParent();

    @MirrorField
    int mResultCode();

    @MirrorField
    Intent mResultData();

    @MirrorField
    IBinder mToken();

    @MirrorMethod
    void onActivityResult(int int0, int int1, Intent Intent2);
}
