package com.pcptoolkit.sandbox.mirror.android.app;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;

@MirrorClassName("android.app.SharedPreferencesImpl")
public interface SharedPreferencesImpl {
    @MirrorConstructor
    SharedPreferencesImpl _new(File File0, int int1);
}
