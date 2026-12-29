package com.pcptoolkit.sandbox.mirror.android.os;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.UserHandle")
public interface UserHandle {
    @MirrorStaticMethod
    Integer myUserId();
}
