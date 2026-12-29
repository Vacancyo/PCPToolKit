package com.pcptoolkit.sandbox.mirror.android.app;

import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.os.Bundle;
import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClassName;

@MirrorClassName("android.app.IActivityManager")
public interface IActivityManager {
    @MirrorMethod
    Integer getTaskForActivity(IBinder IBinder0, boolean boolean1);

    @MirrorMethod
    void overridePendingTransition(IBinder IBinder0, String String1, int int2, int int3);

    @MirrorMethod
    void setRequestedOrientation(IBinder IBinder0, int int1);

    @MirrorMethod
    Integer startActivities();

    @MirrorMethod
    Integer startActivity(@MirrorParamClassName("android.app.IApplicationThread") Object caller, String callingPackage,
                          Intent intent, String resolvedType, IBinder resultTo, String resultWho, int requestCode,
                          int startFlags, @MirrorParamClassName("android.app.ProfilerInfo") Object profilerInfo, Bundle bOptions);

    @MirrorClassName("android.app.IActivityManager$ContentProviderHolder")
    interface ContentProviderHolderMIUI {
        @MirrorField
        ProviderInfo info();

        @MirrorField
        boolean noReleaseNeeded();

        @MirrorField
        IInterface provider();

        @MirrorField
        boolean waitProcessStart();
    }

    @MirrorClassName("android.app.IActivityManager$ContentProviderHolder")
    interface ContentProviderHolder {
        @MirrorField
        ProviderInfo info();

        @MirrorField
        boolean noReleaseNeeded();

        @MirrorField
        IInterface provider();
    }
}
