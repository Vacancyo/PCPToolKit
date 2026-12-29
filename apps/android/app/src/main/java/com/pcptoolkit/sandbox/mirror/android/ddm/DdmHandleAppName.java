package com.pcptoolkit.sandbox.mirror.android.ddm;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.ddm.DdmHandleAppName")
public interface DdmHandleAppName {
    @MirrorStaticMethod
    void setAppName(String String0, int i);
}
