package com.pcptoolkit.sandbox.compat.android;

import android.content.pm.PackageParser;
import android.content.pm.PackageParser.Package;
import android.os.Build;
import android.util.DisplayMetrics;

import java.io.File;

import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParser;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParserLollipop;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParserLollipop22;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParserMarshmallow;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParserNougat;
import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorPackageParserPie;

import static android.os.Build.VERSION_CODES.LOLLIPOP;
import static android.os.Build.VERSION_CODES.LOLLIPOP_MR1;
import static android.os.Build.VERSION_CODES.M;
import static android.os.Build.VERSION_CODES.N;

public class PackageParserCompat {

    public static final int[] GIDS = new int[]{};
    private static final int API_LEVEL = Build.VERSION.SDK_INT;
    private static final int myUserId = 0;


    public static PackageParser createParser(File packageFile) {
        if (API_LEVEL >= M) {
            return MirrorPackageParserMarshmallow.get()._new();
        } else if (API_LEVEL >= LOLLIPOP_MR1) {
            return MirrorPackageParserLollipop22.get()._new();
        } else if (API_LEVEL >= LOLLIPOP) {
            return MirrorPackageParserLollipop.get()._new();
        }
        return null;
    }

    public static Package parsePackage(PackageParser parser, File packageFile, int flags) throws Throwable {
        if (API_LEVEL >= M) {
            return MirrorPackageParserMarshmallow.getWithException(parser).parsePackage(packageFile, flags);
        } else if (API_LEVEL >= LOLLIPOP_MR1) {
            return MirrorPackageParserLollipop22.getWithException(parser).parsePackage(packageFile, flags);
        } else if (API_LEVEL >= LOLLIPOP) {
            return MirrorPackageParserLollipop.getWithException(parser).parsePackage(packageFile, flags);
        } else {
            return MirrorPackageParser.getWithException(parser).parsePackage(packageFile, null,
                    new DisplayMetrics(), flags);
        }
    }

    public static void collectCertificates(PackageParser parser, Package p, int flags) throws Throwable {
        if (BuildCompat.isPie()) {
            MirrorPackageParserPie.getWithException().collectCertificates(p, true);
        } else if (API_LEVEL >= N) {
            MirrorPackageParserNougat.getWithException().collectCertificates(p, flags);
        } else if (API_LEVEL >= M) {
            MirrorPackageParserMarshmallow.getWithException(parser).collectCertificates(p, flags);
        } else if (API_LEVEL >= LOLLIPOP_MR1) {
            MirrorPackageParserLollipop22.getWithException(parser).collectCertificates(p, flags);
        } else if (API_LEVEL >= LOLLIPOP) {
            MirrorPackageParserLollipop.getWithException(parser).collectCertificates(p, flags);
        } else {
            MirrorPackageParser.get(parser).collectCertificates(p, flags);
        }
    }
}
