package com.pcptoolkit.sandbox.mirror.android.providers;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.provider.Settings")
public interface Settings {
    @MirrorClassName("android.provider.Settings$System")
    interface System {
        @MirrorStaticField
        Object sNameValueCache();
    }

    @MirrorClassName("android.provider.Settings$Secure")
    interface Secure {
        @MirrorStaticField
        Object sNameValueCache();
    }

    @MirrorClassName("android.provider.Settings$ContentProviderHolder")
    interface ContentProviderHolder {
        @MirrorField
        IInterface mContentProvider();
    }

    @MirrorClassName("android.provider.Settings$NameValueCache")
    interface NameValueCacheOreo {
        @MirrorField
        Object mProviderHolder();
    }

    @MirrorClassName("android.provider.Settings$NameValueCache")
    interface NameValueCache {
        @MirrorField
        Object mContentProvider();
    }

    @MirrorClassName("android.provider.Settings$Global")
    interface Global {
        @MirrorStaticField
        Object sNameValueCache();
    }
}
