package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.content.pm.PackageManager;
import android.os.IInterface;
import android.os.UserManager;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.pm.LauncherApps")
public interface LauncherApps {
    @MirrorField
    PackageManager mPm();

    @MirrorField
    IInterface mService();

    @MirrorField
    UserManager mUserManager();
}
