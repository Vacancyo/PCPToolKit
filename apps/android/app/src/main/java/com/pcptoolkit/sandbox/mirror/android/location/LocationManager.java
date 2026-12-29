package com.pcptoolkit.sandbox.mirror.android.location;

import android.location.Location;
import android.location.LocationListener;
import android.os.Bundle;
import android.os.IInterface;

import java.util.HashMap;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.location.LocationManager")
public interface LocationManager {
    @MirrorField
    HashMap mGnssNmeaListeners();

    @MirrorField
    HashMap mGnssStatusListeners();

    @MirrorField
    HashMap mGpsNmeaListeners();

    @MirrorField
    HashMap mGpsStatusListeners();

    @MirrorField
    HashMap mListeners();

    @MirrorField
    HashMap mNmeaListeners();

    @MirrorField
    IInterface mService();

    @MirrorClassName("android.location.LocationManager$GnssStatusListenerTransport")
    interface ListenerTransport {
        @MirrorField
        LocationListener mListener();

        @MirrorField
        Object this$0();

        @MirrorMethod
        void onLocationChanged(Location Location0);

        @MirrorMethod
        void onProviderDisabled(String String0);

        @MirrorMethod
        void onProviderEnabled(String String0);

        @MirrorMethod
        void onStatusChanged(String String0, int int1, Bundle Bundle2);
    }

    @MirrorClassName("android.location.LocationManager$GnssStatusListenerTransport")
    interface GpsStatusListenerTransportVIVO {
        @MirrorMethod
        void onSvStatusChanged(int int0, int[] ints1, float[] floats2, float[] floats3, float[] floats4, int int5, int int6, int int7,  long[] longs8);
    }

    @MirrorClassName("android.location.LocationManager$GpsStatusListenerTransport")
    interface GpsStatusListenerTransportSumsungS5 {


    }

    @MirrorClassName("android.location.LocationManager$GpsStatusListenerTransport")
    interface GpsStatusListenerTransportOPPO_R815T {


    }

    @MirrorClassName("android.location.LocationManager$GpsStatusListenerTransport")
    interface GpsStatusListenerTransport {
        @MirrorField
        Object mListener();

        @MirrorField
        Object mNmeaListener();

        @MirrorField
        Object this$0();

        @MirrorMethod
        void onFirstFix(int int0);

        @MirrorMethod
        void onGpsStarted();

        @MirrorMethod
        void onNmeaReceived(long long0, String String1);



    }

    @MirrorClassName("android.location.LocationManager$GnssStatusListenerTransport")
    interface GnssStatusListenerTransportO {


    }

    @MirrorClassName("android.location.LocationManager$GnssStatusListenerTransport")
    interface GnssStatusListenerTransport {
        @MirrorField
        Object mGpsListener();

        @MirrorField
        Object mGpsNmeaListener();

        @MirrorField
        Object this$0();

        @MirrorMethod
        void onFirstFix(int int0);

        @MirrorMethod
        void onGnssStarted();

        @MirrorMethod
        void onNmeaReceived(long long0, String String1);



    }
}
