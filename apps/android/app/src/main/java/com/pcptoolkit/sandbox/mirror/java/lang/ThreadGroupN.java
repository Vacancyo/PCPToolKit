package com.pcptoolkit.sandbox.mirror.java.lang;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("java.lang.ThreadGroup")
public interface ThreadGroupN {
    @MirrorField
    java.lang.ThreadGroup[] groups();

    @MirrorField
    Integer ngroups();

    @MirrorField
    java.lang.ThreadGroup parent();
}
