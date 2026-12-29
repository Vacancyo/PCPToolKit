package com.pcptoolkit.sandbox.mirror.android.security.net.config;

import android.content.Context;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.security.net.config.NetworkSecurityConfigProvider")
public interface NetworkSecurityConfigProvider {
    @MirrorStaticMethod
    void install(Context Context0);
}
