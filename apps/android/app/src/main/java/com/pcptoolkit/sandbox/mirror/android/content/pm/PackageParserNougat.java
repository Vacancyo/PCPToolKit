package com.pcptoolkit.sandbox.mirror.android.content.pm;


import android.content.pm.PackageParser;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.content.pm.PackageParser")
public interface PackageParserNougat {
    @MirrorStaticMethod
    void collectCertificates(PackageParser.Package p, int flags);
}
