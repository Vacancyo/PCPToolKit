package com.pcptoolkit.sandbox.core.system.pm;

import android.os.Parcel;
import android.os.Parcelable;


public class SandboxPackageUserState implements Parcelable {
    public boolean installed;
    public boolean stopped;
    public boolean hidden;

    public SandboxPackageUserState() {
        this.installed = false;
        this.stopped = true;
        this.hidden = false;
    }

    public static SandboxPackageUserState create() {
        SandboxPackageUserState state = new SandboxPackageUserState();
        state.installed = true;
        return state;
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeByte(this.installed ? (byte) 1 : (byte) 0);
        dest.writeByte(this.stopped ? (byte) 1 : (byte) 0);
        dest.writeByte(this.hidden ? (byte) 1 : (byte) 0);
    }

    protected SandboxPackageUserState(Parcel in) {
        this.installed = in.readByte() != 0;
        this.stopped = in.readByte() != 0;
        this.hidden = in.readByte() != 0;
    }

    public SandboxPackageUserState(SandboxPackageUserState state) {
        this.installed = state.installed;
        this.stopped = state.stopped;
        this.hidden = state.hidden;
    }

    public static final Parcelable.Creator<SandboxPackageUserState> CREATOR = new Parcelable.Creator<SandboxPackageUserState>() {
        @Override
        public SandboxPackageUserState createFromParcel(Parcel source) {
            return new SandboxPackageUserState(source);
        }

        @Override
        public SandboxPackageUserState[] newArray(int size) {
            return new SandboxPackageUserState[size];
        }
    };
}
