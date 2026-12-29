package com.pcptoolkit.sandbox.mirror.android.app;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.view.Window;

import java.util.List;
import java.util.Map;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.ActivityThread")
public interface ActivityThread {
    @MirrorField
    Object mAppThread();

    @MirrorStaticField
    IInterface sPackageManager();

    @MirrorStaticField
    IInterface sPermissionManager();

    @MirrorField
    Map<IBinder, Object> mActivities();

    @MirrorField
    Object mBoundApplication();

    @MirrorField
    Handler mH();

    @MirrorField
    Application mInitialApplication();

    @MirrorField
    Instrumentation mInstrumentation();

    @MirrorField
    Map<String, java.lang.ref.WeakReference<?>> mPackages();

    @MirrorField
    Map<?, ?> mProviderMap();

    @MirrorField
    Map<?, ?> mLocalProvidersByName();

    @MirrorStaticMethod
    Object currentActivityThread();

    @MirrorStaticMethod
    Application currentApplication();

    @MirrorStaticMethod
    String currentPackageName();

    @MirrorMethod
    IBinder getApplicationThread();

    @MirrorMethod
    Handler getHandler();

    @MirrorMethod
    String getProcessName();

    @MirrorMethod
    Object getSystemContext();

    @MirrorMethod
    Object getActivityClient(IBinder token);

    @MirrorMethod
    Object getLaunchingActivity(IBinder token);

    @MirrorMethod
    Object getPackageInfo(ApplicationInfo ai, @MirrorParamClassName("android.content.res.CompatibilityInfo") Object compatInfo,
                          int flags);

    @MirrorMethod
    void performNewIntents(IBinder IBinder0, List List1);

    @MirrorMethod
    void sendActivityResult(IBinder IBinder0, String String1, int int2, int int3, Intent Intent4);

    @MirrorClassName("android.app.ActivityThread$CreateServiceData")
    interface CreateServiceData {
        @MirrorField
        Object compatInfo();

        @MirrorField
        ServiceInfo info();

        @MirrorField
        Intent intent();

        @MirrorField
        IBinder token();
    }

    @MirrorClassName("android.app.ActivityThread$H")
    interface H {
        @MirrorStaticField
        int CREATE_SERVICE();

        @MirrorStaticField
        int EXECUTE_TRANSACTION();

        @MirrorStaticField
        int LAUNCH_ACTIVITY();

        @MirrorStaticField
        int SCHEDULE_CRASH();
    }

    @MirrorClassName("android.app.ActivityThread$AppBindData")
    interface AppBindData {
        @MirrorField
        ApplicationInfo appInfo();

        @MirrorField
        Object info();

        @MirrorField
        ComponentName instrumentationName();

        @MirrorField
        String processName();

        @MirrorField
        List<android.content.pm.ProviderInfo> providers();
    }

    @MirrorClassName("android.app.ActivityThread$ProviderKey")
    interface ProviderKeyJBMR1 {
        @MirrorConstructor
        ProviderKeyJBMR1 _new(String String0, int int1);
    }

    @MirrorClassName("android.app.ActivityThread$ProviderClientRecord")
    interface ProviderClientRecordJB {
        @MirrorField
        Object mHolder();

        @MirrorField
        IInterface mProvider();
    }

    @MirrorClassName("android.app.ActivityThread$ProviderClientRecord")
    interface ProviderClientRecordP {
        @MirrorConstructor
        ProviderClientRecordP _new();

        @MirrorField
        String[] mNames();

        @MirrorField
        IInterface mProvider();
    }

    @MirrorClassName("android.app.ActivityThread$ProviderClientRecord")
    interface ProviderClientRecord {
        @MirrorConstructor
        ProviderClientRecord _new();

        @MirrorField
        String mName();

        @MirrorField
        IInterface mProvider();
    }

    @MirrorClassName("android.app.ActivityThread$ActivityClientRecord")
    interface ActivityClientRecord {
        @MirrorField
        Activity activity();

        @MirrorField
        ActivityInfo activityInfo();

        @MirrorField
        Intent intent();

        @MirrorField
        Boolean isTopResumedActivity();

        @MirrorField
        IBinder token();

        @MirrorField
        Object packageInfo();

        @MirrorField
        Window window();

        @MirrorMethod
        String toString();

        @MirrorField
        boolean mPreserveWindow();
    }
}
