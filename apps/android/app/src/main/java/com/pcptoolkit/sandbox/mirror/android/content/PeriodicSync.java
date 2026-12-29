package com.pcptoolkit.sandbox.mirror.android.content;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.PeriodicSync")
public interface PeriodicSync {
    @MirrorField
    long flexTime();
}
