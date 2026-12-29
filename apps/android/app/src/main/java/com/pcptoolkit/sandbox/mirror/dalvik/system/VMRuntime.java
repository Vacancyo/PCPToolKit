package com.pcptoolkit.sandbox.mirror.dalvik.system;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("dalvik.system.VMRuntime")
public interface VMRuntime {
    @MirrorStaticMethod
    String getCurrentInstructionSet();

    @MirrorStaticMethod
    Object getRuntime();

    @MirrorStaticMethod
    Boolean is64BitAbi(String String0);

    @MirrorMethod
    Boolean is64Bit();

    @MirrorMethod
    Boolean isJavaDebuggable();

    @MirrorMethod
    void setTargetSdkVersion(int int0);
}
