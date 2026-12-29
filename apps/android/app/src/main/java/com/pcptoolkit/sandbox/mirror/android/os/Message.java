package com.pcptoolkit.sandbox.mirror.android.os;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.Message")
public interface Message {
    @MirrorStaticMethod
    void updateCheckRecycle(int int0);
}
