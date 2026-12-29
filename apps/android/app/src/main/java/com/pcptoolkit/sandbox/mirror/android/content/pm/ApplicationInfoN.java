package com.pcptoolkit.sandbox.mirror.android.content.pm;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.pm.ApplicationInfo")
public interface ApplicationInfoN {
    @MirrorField
    String credentialEncryptedDataDir();

    @MirrorField
    String credentialProtectedDataDir();

    @MirrorField
    String deviceEncryptedDataDir();

    @MirrorField
    String deviceProtectedDataDir();
}
