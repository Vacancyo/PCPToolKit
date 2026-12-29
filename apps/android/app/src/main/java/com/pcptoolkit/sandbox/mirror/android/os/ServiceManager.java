package com.pcptoolkit.sandbox.mirror.android.os;

import android.os.IBinder;
import android.os.IInterface;

import java.util.Map;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.os.ServiceManager")
public interface ServiceManager {
    @MirrorStaticField
    Map<String, IBinder> sCache();

    @MirrorStaticField
    IInterface sServiceManager();

    @MirrorStaticMethod
    void addService(String String0, IBinder IBinder1);

    @MirrorStaticMethod
    IBinder checkService();

    @MirrorStaticMethod
    IInterface getIServiceManager();

    @MirrorStaticMethod
    IBinder getService(String name);

    @MirrorStaticMethod
    String[] listServices();
}
