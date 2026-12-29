package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.content.ComponentName;
import android.content.pm.ActivityInfo;
import android.content.pm.PermissionGroupInfo;
import android.content.pm.PermissionInfo;
import android.content.pm.ProviderInfo;
import android.content.pm.ServiceInfo;
import android.content.pm.Signature;
import android.os.Bundle;
import android.util.DisplayMetrics;

import java.io.File;
import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.content.pm.PackageParser")
public interface PackageParser {
    @MirrorConstructor
    android.content.pm.PackageParser _new(String String0);
















    @MirrorMethod
    void collectCertificates(android.content.pm.PackageParser.Package p, int flags);

    @MirrorMethod
    android.content.pm.PackageParser.Package parsePackage(File File0, String String1, DisplayMetrics DisplayMetrics2, int int3);

    @MirrorClassName("android.content.pm.PackageParser$SigningDetails")
    interface SigningDetails {
        @MirrorField
        Signature[] pastSigningCertificates();

        @MirrorField
        Signature[] signatures();

        @MirrorMethod
        Boolean hasPastSigningCertificates();

        @MirrorMethod
        Boolean hasSignatures();
    }

    @MirrorClassName("android.content.pm.PackageParser$Component")
    interface Component {
        @MirrorField
        String className();

        @MirrorField
        ComponentName componentName();

        @MirrorField
        List<android.content.IntentFilter> intents();
    }

    @MirrorClassName("android.content.pm.PackageParser$PermissionGroup")
    interface PermissionGroup {
        @MirrorField
        PermissionGroupInfo info();
    }

    @MirrorClassName("android.content.pm.PackageParser$Permission")
    interface Permission {
        @MirrorField
        PermissionInfo info();
    }

    @MirrorClassName("android.content.pm.PackageParser$Service")
    interface Service {
        @MirrorField
        ServiceInfo info();
    }

    @MirrorClassName("android.content.pm.PackageParser$Provider")
    interface Provider {
        @MirrorField
        ProviderInfo info();
    }

    @MirrorClassName("android.content.pm.PackageParser$Activity")
    interface Activity {
        @MirrorField
        ActivityInfo info();
    }

    @MirrorClassName("android.content.pm.PackageParser$Package")
    interface Package {
        @MirrorField
        List activities();

        @MirrorField
        Bundle mAppMetaData();

        @MirrorField
        String mSharedUserId();

        @MirrorField
        Signature[] mSignatures();

        @MirrorField
        Object mSigningDetails();

        @MirrorField
        Integer mVersionCode();

        @MirrorField
        String packageName();

        @MirrorField
        List permissionGroups();

        @MirrorField
        List permissions();

        @MirrorField
        List<String> protectedBroadcasts();

        @MirrorField
        List providers();

        @MirrorField
        List receivers();

        @MirrorField
        List<String> requestedPermissions();

        @MirrorField
        List services();
    }
}
