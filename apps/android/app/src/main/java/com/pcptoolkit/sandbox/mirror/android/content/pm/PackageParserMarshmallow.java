package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.content.pm.PackageParser;
import android.content.pm.PackageParser.Package;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.content.pm.PackageParser")
public interface PackageParserMarshmallow {
    @MirrorConstructor
    PackageParser _new();
















    @MirrorMethod
    void collectCertificates(Package p, int flags);

    @MirrorMethod
    Package parsePackage(File File0, int int1);
}
