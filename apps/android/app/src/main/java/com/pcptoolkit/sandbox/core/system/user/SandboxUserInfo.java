package com.pcptoolkit.sandbox.core.system.user;

import android.os.Parcel;
import android.os.Parcelable;


public class SandboxUserInfo implements Parcelable {
    public int id;
    public SandboxUserStatus status;
    public String name;
    public long createTime;

    SandboxUserInfo() {
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(this.id);
        dest.writeInt(this.status == null ? -1 : this.status.ordinal());
        dest.writeString(this.name);
        dest.writeLong(this.createTime);
    }

    protected SandboxUserInfo(Parcel in) {
        this.id = in.readInt();
        int tmpStatus = in.readInt();
        this.status = tmpStatus == -1 ? null : SandboxUserStatus.values()[tmpStatus];
        this.name = in.readString();
        this.createTime = in.readLong();
    }

    public static final Creator<SandboxUserInfo> CREATOR = new Creator<SandboxUserInfo>() {
        @Override
        public SandboxUserInfo createFromParcel(Parcel source) {
            return new SandboxUserInfo(source);
        }

        @Override
        public SandboxUserInfo[] newArray(int size) {
            return new SandboxUserInfo[size];
        }
    };

    @Override
    public String toString() {
        return "SandboxUserInfo{" +
                "id=" + id +
                ", status=" + status +
                ", name='" + name + '\'' +
                ", createTime=" + createTime +
                '}';
    }
}
