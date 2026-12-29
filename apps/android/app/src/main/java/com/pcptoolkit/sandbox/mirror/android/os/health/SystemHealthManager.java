package com.pcptoolkit.sandbox.mirror.android.os.health;

import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.os.health.SystemHealthManager")
public interface SystemHealthManager {
    @MirrorField
    IInterface mBatteryStats();
}
