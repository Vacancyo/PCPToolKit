package com.pcptoolkit.sandbox.mirror.java.lang;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("java.lang.ThreadGroup")
public interface ThreadGroup {
    @MirrorField
    List<java.lang.ThreadGroup> groups();

    @MirrorField
    java.lang.ThreadGroup parent();
}
