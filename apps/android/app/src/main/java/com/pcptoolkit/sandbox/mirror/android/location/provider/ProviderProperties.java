package com.pcptoolkit.sandbox.mirror.android.location.provider;


import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.location.provider.ProviderProperties")
public interface ProviderProperties {
    @MirrorField
    boolean mHasNetworkRequirement();

    @MirrorField
    boolean mHasSatelliteRequirement();

    @MirrorField
    boolean mHasCellRequirement();

    @MirrorField
    boolean mHasMonetaryCost();

    @MirrorField
    boolean mHasAltitudeSupport();

    @MirrorField
    boolean mHasSpeedSupport();

    @MirrorField
    boolean mHasBearingSupport();
}
