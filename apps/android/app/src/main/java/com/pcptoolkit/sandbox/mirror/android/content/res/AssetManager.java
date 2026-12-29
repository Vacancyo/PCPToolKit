package com.pcptoolkit.sandbox.mirror.android.content.res;

import android.content.res.Configuration;
import android.util.DisplayMetrics;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.content.res.AssetManager")
public interface AssetManager {
    @MirrorConstructor
    android.content.res.AssetManager _new();

    @MirrorMethod
    Integer addAssetPath(String String0);

    @MirrorMethod
    Configuration getConfiguration();

    @MirrorMethod
    DisplayMetrics getDisplayMetrics();
}
