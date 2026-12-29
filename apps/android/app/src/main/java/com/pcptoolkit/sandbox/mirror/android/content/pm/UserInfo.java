package com.pcptoolkit.sandbox.mirror.android.content.pm;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.content.pm.UserInfo")
public interface UserInfo {
    @MirrorConstructor
    Object _new(int id, String name, int flags);

    @MirrorStaticField
    int FLAG_PRIMARY();
}
