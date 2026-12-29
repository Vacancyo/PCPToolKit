package com.pcptoolkit.sandbox.mirror.android.telephony;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;


@MirrorClassName("android.telephony.TelephonyManager")
public interface TelephonyManager {

    @MirrorStaticMethod
    Object getSubscriberInfoService();

    @MirrorStaticField
    boolean sServiceHandleCacheEnabled();

    @MirrorStaticField
    IInterface sIPhoneSubInfo();
}
