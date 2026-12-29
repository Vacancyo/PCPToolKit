package com.pcptoolkit.sandbox.mirror.android.telephony;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.telephony.SmsManager")
public interface SmsManager {
    @MirrorMethod
    Boolean getAutoPersisting();

    @MirrorMethod
    void setAutoPersisting(boolean boolean0);
}
