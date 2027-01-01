package com.pcptoolkit.sandbox.entity;

import android.content.ComponentName;
import android.os.Parcel;
import android.os.Parcelable;


public class UnbindRecord implements Parcelable {
    private int bindCount;
    private int startId;
    private ComponentName componentName;

    public int getStartId() {
        return startId;
    }

    public void setStartId(int startId) {
        this.startId = startId;
    }

    public int getBindCount() {
        return bindCount;
    }

    public void setBindCount(int bindCount) {
        this.bindCount = bindCount;
    }

    public ComponentName getComponentName() {
        return componentName;
    }

    public void setComponentName(ComponentName componentName) {
        this.componentName = componentName;
    }

    public static Creator<UnbindRecord> getCREATOR() {
        return CREATOR;
    }

    public UnbindRecord() {
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(this.bindCount);
        dest.writeInt(this.startId);
        dest.writeParcelable(this.componentName, flags);
    }

    protected UnbindRecord(Parcel in) {
        this.bindCount = in.readInt();
        this.startId = in.readInt();
        this.componentName = in.readParcelable(ComponentName.class.getClassLoader());
    }

    public static final Creator<UnbindRecord> CREATOR = new Creator<UnbindRecord>() {
        @Override
        public UnbindRecord createFromParcel(Parcel source) {
            return new UnbindRecord(source);
        }

        @Override
        public UnbindRecord[] newArray(int size) {
            return new UnbindRecord[size];
        }
    };
}
