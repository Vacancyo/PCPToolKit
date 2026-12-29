package com.pcptoolkit.sandbox.mirror.java.io;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("java.io.File")
public interface File {
    @MirrorStaticField
    Object fs();
}
