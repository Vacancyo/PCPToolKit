package com.pcptoolkit.sandbox.mirror.android.rms.resource;

import java.util.Map;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.rms.resource.ReceiverResource")
public interface ReceiverResourceO {
    @MirrorField
    Map<Integer, java.util.List<String>> mWhiteListMap();
}
