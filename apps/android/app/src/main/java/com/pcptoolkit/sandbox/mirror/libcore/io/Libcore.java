package com.pcptoolkit.sandbox.mirror.libcore.io;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("libcore.io.Libcore")
public interface Libcore {
    @MirrorStaticField
    Object os();
}
