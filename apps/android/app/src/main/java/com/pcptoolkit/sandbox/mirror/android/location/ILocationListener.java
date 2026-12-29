package com.pcptoolkit.sandbox.mirror.android.location;

import android.location.Location;
import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.location.ILocationListener")
public interface ILocationListener {
    @MirrorMethod
    void onLocationChanged(Location Location0);

    @MirrorClassName("android.location.ILocationListener$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
