package com.pcptoolkit.sandbox.mirror.android.os;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.Process")
public interface Process {
    @MirrorStaticMethod
    void setArgV0(String String0);
}
