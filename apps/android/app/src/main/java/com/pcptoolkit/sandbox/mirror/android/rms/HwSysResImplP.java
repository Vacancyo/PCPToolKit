package com.pcptoolkit.sandbox.mirror.android.rms;

import java.util.Map;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.rms.HwSysResImpl")
public interface HwSysResImplP {
    @MirrorField
    Map<Integer, java.util.ArrayList<String>> mWhiteListMap();
}
