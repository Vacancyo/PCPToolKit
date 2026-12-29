package com.pcptoolkit.sandbox.mirror.android.media;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.media.MediaRouter")
public interface MediaRouter {
    @MirrorStaticField
    Object sStatic();

    @MirrorClassName("android.media.MediaRouter$Static")
    interface StaticKitkat {
        @MirrorField
        IInterface mMediaRouterService();
    }

    @MirrorClassName("android.media.MediaRouter$Static")
    interface Static {
        @MirrorField
        IInterface mAudioService();
    }
}
