package com.pcptoolkit.sandbox.mirror.android.location;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("com.pcptoolkit.sandbox.entity.location.SandboxRoutePassport")
public interface RoutePassportL {
    @MirrorField
    String provider();

    @MirrorMethod
    String getProvider();
}
