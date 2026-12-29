package com.pcptoolkit.sandbox.mirror.android.widget;

import android.content.pm.ApplicationInfo;

import java.util.ArrayList;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.widget.RemoteViews")
public interface RemoteViews {
    @MirrorField
    ArrayList<Object> mActions();

    @MirrorField
    ApplicationInfo mApplication();

    @MirrorField
    String mPackage();
}
