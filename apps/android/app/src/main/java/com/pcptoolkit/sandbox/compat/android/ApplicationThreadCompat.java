package com.pcptoolkit.sandbox.compat.android;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorApplicationThreadNative;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIApplicationThreadOreoStub;

public class ApplicationThreadCompat {

    public static IInterface asInterface(IBinder binder) {
        if (BuildCompat.isOreo()) {
            return MirrorIApplicationThreadOreoStub.get().asInterface(binder);
        }
        return MirrorApplicationThreadNative.get().asInterface(binder);
    }
}
