package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.content.pm.PackageParser.SigningDetails;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.pm.SigningInfo")
public interface SigningInfo {
    @MirrorConstructor
    android.content.pm.SigningInfo _new(SigningDetails SigningDetails0);

    @MirrorField
    SigningDetails mSigningDetails();
}
