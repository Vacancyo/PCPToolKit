package com.pcptoolkit.sandbox.entity.location;

import android.os.Parcel;
import android.os.Parcelable;

public class SandboxCell implements Parcelable {
    

    public int MCC;
    public int MNC;
    public int LAC;
    public int CID;
    public int TYPE;
    public static final int NETWORK_TYPE_UNKNOWN = 0;
    
    public static final int NETWORK_TYPE_GPRS = 1;
    
    public static final int NETWORK_TYPE_EDGE = 2;
    
    public static final int NETWORK_TYPE_UMTS = 3;
    
    public static final int NETWORK_TYPE_CDMA = 4;
    
    public static final int NETWORK_TYPE_EVDO_0 = 5;
    
    public static final int NETWORK_TYPE_EVDO_A = 6;
    
    public static final int NETWORK_TYPE_1xRTT = 7;
    
    public static final int PHONE_TYPE_NONE = 0;
    
    public static final int PHONE_TYPE_GSM = 1;
    
    public static final int PHONE_TYPE_CDMA = 2;

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(this.MCC);
        dest.writeInt(this.MNC);
        dest.writeInt(this.LAC);
        dest.writeInt(this.CID);
        dest.writeInt(this.TYPE);
    }

    public  SandboxCell(){}
    public SandboxCell(int MCC, int MNC, int LAC, int CID) {
        this.TYPE = this.PHONE_TYPE_GSM;
        this.MCC = MCC;
        this.CID = CID;
        this.MNC = MNC;
        this.LAC = LAC;
    }

    public SandboxCell(Parcel in) {
        this.MCC = in.readInt();
        this.MNC = in.readInt();
        this.LAC = in.readInt();
        this.CID = in.readInt();
        this.TYPE = in.readInt();
    }

    public static final Parcelable.Creator<SandboxCell> CREATOR = new Parcelable.Creator<SandboxCell>() {
        @Override
        public SandboxCell createFromParcel(Parcel source) {
            return new SandboxCell(source);
        }

        @Override
        public SandboxCell[] newArray(int size) {
            return new SandboxCell[size];
        }
    };
}

