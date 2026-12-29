package com.pcptoolkit.sandbox.mirror.android.content;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.ContentProviderClient")
public interface ContentProviderClient {
    @MirrorField
    IInterface mContentProvider();
}
