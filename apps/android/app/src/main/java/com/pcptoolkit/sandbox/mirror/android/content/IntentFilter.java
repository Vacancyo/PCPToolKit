package com.pcptoolkit.sandbox.mirror.android.content;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.IntentFilter")
public interface IntentFilter {
    @MirrorField
    List<String> mActions();

    @MirrorField
    List<String> mCategories();
}
