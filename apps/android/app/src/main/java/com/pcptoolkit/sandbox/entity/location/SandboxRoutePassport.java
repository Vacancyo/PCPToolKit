package com.pcptoolkit.sandbox.entity.location;

import android.os.Parcel;
import android.os.Parcelable;

/**
 * Project-owned location parcel used for compatibility paths.
 */
public final class SandboxRoutePassport implements Parcelable {

    private String provider;

    public SandboxRoutePassport() {
    }

    public SandboxRoutePassport(String provider) {
        this.provider = provider;
    }

    public SandboxRoutePassport(SandboxRoutePassport other) {
        this.provider = other == null ? null : other.provider;
    }

    private SandboxRoutePassport(Parcel in) {
        provider = in.readString();
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeString(provider);
    }

    public static final Creator<SandboxRoutePassport> CREATOR = new Creator<SandboxRoutePassport>() {
        @Override
        public SandboxRoutePassport createFromParcel(Parcel in) {
            return new SandboxRoutePassport(in);
        }

        @Override
        public SandboxRoutePassport[] newArray(int size) {
            return new SandboxRoutePassport[size];
        }
    };
}