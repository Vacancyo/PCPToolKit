package com.pcptoolkit.sandbox.mirror.android.os;

import java.io.FileDescriptor;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.os.MemoryFile")
public interface MemoryFile {
    @MirrorMethod
    FileDescriptor getFileDescriptor();
}
