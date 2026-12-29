package com.pcptoolkit.sandbox.mirror.android.content.pm;

import android.os.Parcelable;
import android.os.Parcelable.Creator;

import java.util.List;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticField;

@MirrorClassName("android.content.pm.ParceledListSlice")
public interface ParceledListSlice {
    @MirrorConstructor
    Object _new();

    @MirrorConstructor
    Object _new(List<?> List0);

    @MirrorStaticField
    Creator CREATOR();

    @MirrorMethod
    Boolean append(Object item);

    @MirrorMethod
    List<?> getList();

    @MirrorMethod
    Boolean isLastSlice();

    @MirrorMethod
    Parcelable populateList();

    @MirrorMethod
    void setLastSlice(boolean b);
}
