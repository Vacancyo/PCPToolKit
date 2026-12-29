package com.pcptoolkit.sandbox.mirror.android.app;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.app.WallpaperManager")
public interface WallpaperManager {
    @MirrorStaticField
    Object sGlobals();

    @MirrorClassName("android.app.WallpaperManager$Globals")
    interface Globals {
        @MirrorField
        Object mService();
    }
}
