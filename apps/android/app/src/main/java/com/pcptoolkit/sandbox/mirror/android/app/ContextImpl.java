package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.ContextImpl")
public interface ContextImpl {
    @MirrorField
    String mBasePackageName();

    @MirrorField
    ContentResolver mContentResolver();

    @MirrorField
    Object mPackageInfo();

    @MirrorField
    PackageManager mPackageManager();

    @MirrorStaticMethod
    Object createAppContext();

    @MirrorMethod
    Context getReceiverRestrictedContext();

    @MirrorMethod
    void setOuterContext(Context Context0);

    @MirrorMethod
    Object getAttributionSource();

    @MirrorMethod
    PackageManager getPackageManager();
}
