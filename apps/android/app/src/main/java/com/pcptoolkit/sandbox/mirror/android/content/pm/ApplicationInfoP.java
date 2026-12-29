package com.pcptoolkit.sandbox.mirror.android.content.pm;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.content.pm.ApplicationInfo")
public interface ApplicationInfoP {
    @MirrorField
    String[] splitClassLoaderNames();

    @MirrorMethod
    void setHiddenApiEnforcementPolicy(int int0);
}
