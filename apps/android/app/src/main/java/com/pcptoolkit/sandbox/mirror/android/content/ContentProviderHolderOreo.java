package com.pcptoolkit.sandbox.mirror.android.content;

import android.content.pm.ProviderInfo;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.ContentProviderHolder")
public interface ContentProviderHolderOreo {
    @MirrorField
    ProviderInfo info();

    @MirrorField
    boolean noReleaseNeeded();

    @MirrorField
    IInterface provider();
}
