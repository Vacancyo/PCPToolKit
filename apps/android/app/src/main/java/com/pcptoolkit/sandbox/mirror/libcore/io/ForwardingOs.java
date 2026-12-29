package com.pcptoolkit.sandbox.mirror.libcore.io;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("libcore.io.ForwardingOs")
public interface ForwardingOs {
    @MirrorField
    Object os();
}
