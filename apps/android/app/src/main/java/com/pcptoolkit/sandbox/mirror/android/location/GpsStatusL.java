package com.pcptoolkit.sandbox.mirror.android.location;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.location.GpsStatus")
public interface GpsStatusL {
    @MirrorMethod
    void setStatus(int int0, int[] ints1, float[] floats2, float[] floats3, float[] floats4, int[] ints5, int[] ints6, int[] ints7);
}
