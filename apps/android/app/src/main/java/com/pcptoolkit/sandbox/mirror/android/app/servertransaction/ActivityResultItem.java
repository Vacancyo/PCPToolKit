package com.pcptoolkit.sandbox.mirror.android.app.servertransaction;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.servertransaction.ActivityResultItem")
public interface ActivityResultItem {
    @MirrorField
    List mResultInfoList();
}
