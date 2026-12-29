package com.pcptoolkit.sandbox.mirror.android.content.pm;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.pm.ApplicationInfo")
public interface ApplicationInfoL {
    @MirrorField
    String primaryCpuAbi();

    @MirrorField
    Integer privateFlags();

    @MirrorField
    String scanPublicSourceDir();

    @MirrorField
    String scanSourceDir();

    @MirrorField
    String secondaryCpuAbi();

    @MirrorField
    String secondaryNativeLibraryDir();

    @MirrorField
    String[] splitPublicSourceDirs();

    @MirrorField
    String[] splitSourceDirs();
}
