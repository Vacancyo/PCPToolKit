package com.pcptoolkit.sandbox.mirror.android.rms.resource;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.rms.resource.ReceiverResource")
public interface ReceiverResourceN {
    @MirrorField
    List<String> mWhiteList();
}
