package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.graphics.Bitmap;
import android.net.Uri;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("mirror.android.content.pm.PackageInstaller")
public interface PackageInstaller {
    @MirrorClassName("android.content.pm.PackageInstaller$SessionParams")
    interface SessionParamsMarshmallow {
        @MirrorField
        String abiOverride();

        @MirrorField
        Bitmap appIcon();

        @MirrorField
        long appIconLastModified();

        @MirrorField
        String appLabel();

        @MirrorField
        String appPackageName();

        @MirrorField
        String[] grantedRuntimePermissions();

        @MirrorField
        int installFlags();

        @MirrorField
        int installLocation();

        @MirrorField
        int mode();

        @MirrorField
        Uri originatingUri();

        @MirrorField
        Uri referrerUri();

        @MirrorField
        long sizeBytes();

        @MirrorField
        String volumeUuid();
    }

    @MirrorClassName("android.content.pm.PackageInstaller$SessionParams")
    interface SessionParamsLOLLIPOP {
        @MirrorField
        String abiOverride();

        @MirrorField
        Bitmap appIcon();

        @MirrorField
        long appIconLastModified();

        @MirrorField
        String appLabel();

        @MirrorField
        String appPackageName();

        @MirrorField
        int installFlags();

        @MirrorField
        int installLocation();

        @MirrorField
        int mode();

        @MirrorField
        Uri originatingUri();

        @MirrorField
        Uri referrerUri();

        @MirrorField
        long sizeBytes();
    }

    @MirrorClassName("android.content.pm.PackageInstaller$SessionInfo")
    interface SessionInfo {
        @MirrorConstructor
        SessionInfo _new();

        @MirrorField
        boolean active();

        @MirrorField
        Bitmap appIcon();

        @MirrorField
        CharSequence appLabel();

        @MirrorField
        String appPackageName();

        @MirrorField
        String installerPackageName();

        @MirrorField
        int mode();

        @MirrorField
        float progress();

        @MirrorField
        String resolvedBaseCodePath();

        @MirrorField
        boolean sealed();

        @MirrorField
        int sessionId();

        @MirrorField
        long sizeBytes();
    }
}
