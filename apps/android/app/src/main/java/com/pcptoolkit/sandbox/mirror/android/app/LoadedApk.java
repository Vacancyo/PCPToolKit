package com.pcptoolkit.sandbox.mirror.android.app;

import android.app.Application;
import android.app.IServiceConnection;
import android.app.Instrumentation;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IIntentReceiver;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.os.Handler;
import android.os.IInterface;

import java.io.File;
import java.lang.ref.WeakReference;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.LoadedApk")
public interface LoadedApk {
    @MirrorField
    Application mApplication();

    @MirrorField
    ApplicationInfo mApplicationInfo();

    @MirrorField
    File mCredentialProtectedDataDirFile();

    @MirrorField
    String mDataDir();

    @MirrorField
    File mDataDirFile();

    @MirrorField
    File mDeviceProtectedDataDirFile();

    @MirrorField
    String mLibDir();

    @MirrorField
    boolean mSecurityViolation();

    @MirrorField
    boolean mPackageName();

    @MirrorMethod
    Object getResources();

    @MirrorMethod
    IServiceConnection forgetServiceDispatcher(Context Context0, ServiceConnection ServiceConnection1);

    @MirrorMethod
    ClassLoader getClassLoader();

    @MirrorMethod
    IServiceConnection getServiceDispatcher(ServiceConnection ServiceConnection0, Context Context1, Handler Handler2, int int3);

    @MirrorMethod
    Application makeApplication(boolean boolean0, Instrumentation Instrumentation1);

    @MirrorClassName("android.app.LoadedApk$ServiceDispatcher")
    interface ServiceDispatcher {
        @MirrorField
        ServiceConnection mConnection();

        @MirrorField
        Context mContext();

        @MirrorClassName("android.app.LoadedApk$ServiceDispatcher$InnerConnection")
        interface InnerConnection {
            @MirrorField
            WeakReference<?> mDispatcher();
        }
    }

    @MirrorClassName("android.app.LoadedApk$ReceiverDispatcher")
    interface ReceiverDispatcher {
        @MirrorField
        IIntentReceiver mIIntentReceiver();

        @MirrorField
        BroadcastReceiver mReceiver();

        @MirrorMethod
        IInterface getIIntentReceiver();

        @MirrorClassName("android.app.LoadedApk$ReceiverDispatcher$InnerReceiver")
        interface InnerReceiver {
            @MirrorField
            WeakReference<?> mDispatcher();
        }
    }
}
