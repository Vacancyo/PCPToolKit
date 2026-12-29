package com.pcptoolkit.sandbox.mirror.android.content;

import android.content.Intent;
import android.os.Bundle;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.content.IIntentReceiver")
public interface IIntentReceiver {
    @MirrorMethod
    void performReceive(Intent intent, int resultCode, String data, Bundle extras, boolean ordered, boolean sticky, int sendingUser);
}
