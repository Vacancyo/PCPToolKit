package com.pcptoolkit.sandbox.mirror.android.os;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.StrictMode")
public interface StrictMode {
    @MirrorStaticField
    int DETECT_VM_FILE_URI_EXPOSURE();

    @MirrorStaticField
    int PENALTY_DEATH_ON_FILE_URI_EXPOSURE();

    @MirrorStaticField
    int sVmPolicyMask();

    @MirrorStaticMethod
    void disableDeathOnFileUriExposure();
}
