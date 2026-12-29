package com.pcptoolkit.sandbox.entity.location;


import android.os.Parcel;
import android.os.Parcelable;

import java.util.List;


public class SandboxLocationConfig implements Parcelable {

    public int pattern;
    public SandboxCell cell;
    public List<SandboxCell> allCell;
    public List<SandboxCell> neighboringCellInfo;
    public SandboxLocation location;

    @Override
    public int describeContents() {
        return 0;
    }

    public SandboxLocationConfig() {
    }

    public SandboxLocationConfig(Parcel in) {
        refresh(in);
    }


    public void refresh(Parcel in) {
        this.pattern = in.readInt();
        this.cell = in.readParcelable(SandboxCell.class.getClassLoader());
        this.allCell = in.createTypedArrayList(SandboxCell.CREATOR);
        this.neighboringCellInfo = in.createTypedArrayList(SandboxCell.CREATOR);
        this.location = in.readParcelable(SandboxLocation.class.getClassLoader());
    }


    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(this.pattern);
        dest.writeParcelable(this.cell, flags);
        dest.writeTypedList(this.allCell);
        dest.writeTypedList(this.neighboringCellInfo);
        dest.writeParcelable(this.location, flags);
    }

    public static final Creator<SandboxLocationConfig> CREATOR = new Creator<SandboxLocationConfig>() {
        @Override
        public SandboxLocationConfig createFromParcel(Parcel source) {
            return new SandboxLocationConfig(source);
        }

        @Override
        public SandboxLocationConfig[] newArray(int size) {
            return new SandboxLocationConfig[size];
        }
    };
}
