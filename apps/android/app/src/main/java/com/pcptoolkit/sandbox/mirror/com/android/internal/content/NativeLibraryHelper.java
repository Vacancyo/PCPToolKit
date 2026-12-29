package com.pcptoolkit.sandbox.mirror.com.android.internal.content;

import java.io.File;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("com.android.internal.content.NativeLibraryHelper")
public interface NativeLibraryHelper {
    @MirrorStaticMethod
    Integer copyNativeBinaries(Handle Handle0, File File1, String String2);

    @MirrorStaticMethod
    Integer findSupportedAbi(Handle Handle0, @MirrorParamClassName("[Ljava.lang.String;") String[] strings);

    @MirrorClassName("com.android.internal.content.NativeLibraryHelper$Handle")
    interface Handle {
        @MirrorField
        boolean extractNativeLibs();

        @MirrorStaticMethod
        Object create(File File0);
    }
}
