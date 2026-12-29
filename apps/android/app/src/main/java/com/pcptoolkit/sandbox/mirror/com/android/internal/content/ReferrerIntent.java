package com.pcptoolkit.sandbox.mirror.com.android.internal.content;

import android.content.Intent;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;

@MirrorClassName("com.android.internal.content.ReferrerIntent")
public interface ReferrerIntent {
    @MirrorConstructor
    Intent _new(Intent Intent0, String String1);
}
