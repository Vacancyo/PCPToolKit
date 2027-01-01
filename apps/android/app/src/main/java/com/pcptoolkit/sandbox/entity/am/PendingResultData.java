package com.pcptoolkit.sandbox.entity.am;

import android.content.BroadcastReceiver;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Parcelable;

import java.util.UUID;

import com.pcptoolkit.sandbox.mirror.android.content.MirrorBroadcastReceiverPendingResult;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorBroadcastReceiverPendingResultM;
import com.pcptoolkit.sandbox.mirror.android.content.BroadcastReceiverPendingResultContext;
import com.pcptoolkit.sandbox.mirror.android.content.BroadcastReceiverPendingResultMContext;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


public class PendingResultData implements Parcelable {
    public int type;
    public boolean orderedHint;
    public boolean initialStickyHint;
    public IBinder token;
    public int sendingUser;
    public int flags;
    public int resultCode;
    public String resultData;
    public Bundle resultExtras;
    public boolean abortBroadcast;
    public boolean finished;
    public String broadcastToken;

    public PendingResultData(BroadcastReceiver.PendingResult pendingResult) {
        broadcastToken = UUID.randomUUID().toString();
        if (BuildCompat.isM()) {
            BroadcastReceiverPendingResultMContext resultMContext = MirrorBroadcastReceiverPendingResultM.get(pendingResult);
            type = resultMContext.mType();
            orderedHint = resultMContext.mOrderedHint();
            initialStickyHint = resultMContext.mInitialStickyHint();
            token = resultMContext.mToken();
            sendingUser = resultMContext.mSendingUser();
            flags = resultMContext.mFlags();
            resultData = resultMContext.mResultData();
            resultExtras = resultMContext.mResultExtras();
            abortBroadcast = resultMContext.mAbortBroadcast();
            finished = resultMContext.mFinished();
        } else {
            BroadcastReceiverPendingResultContext resultContext = MirrorBroadcastReceiverPendingResult.get(pendingResult);
            type = resultContext.mType();
            orderedHint = resultContext.mOrderedHint();
            initialStickyHint = resultContext.mInitialStickyHint();
            token = resultContext.mToken();
            sendingUser = resultContext.mSendingUser();
            resultData = resultContext.mResultData();
            resultExtras = resultContext.mResultExtras();
            abortBroadcast = resultContext.mAbortBroadcast();
            finished = resultContext.mFinished();
        }
    }

    public BroadcastReceiver.PendingResult build() {
        if (BuildCompat.isM()) {
            return MirrorBroadcastReceiverPendingResultM.get()._new(resultCode, resultData, resultExtras, type, orderedHint, initialStickyHint, token, sendingUser, flags);
        } else {
            return MirrorBroadcastReceiverPendingResult.get()._new(resultCode, resultData, resultExtras, type, orderedHint, initialStickyHint, token, sendingUser);
        }
    }


    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(this.type);
        dest.writeByte(this.orderedHint ? (byte) 1 : (byte) 0);
        dest.writeByte(this.initialStickyHint ? (byte) 1 : (byte) 0);
        dest.writeStrongBinder(this.token);
        dest.writeInt(this.sendingUser);
        dest.writeInt(this.flags);
        dest.writeInt(this.resultCode);
        dest.writeString(this.resultData);
        dest.writeBundle(this.resultExtras);
        dest.writeByte(this.abortBroadcast ? (byte) 1 : (byte) 0);
        dest.writeByte(this.finished ? (byte) 1 : (byte) 0);
        dest.writeString(this.broadcastToken);
    }

    public void readFromParcel(Parcel source) {
        this.type = source.readInt();
        this.orderedHint = source.readByte() != 0;
        this.initialStickyHint = source.readByte() != 0;
        this.token = source.readStrongBinder();
        this.sendingUser = source.readInt();
        this.flags = source.readInt();
        this.resultCode = source.readInt();
        this.resultData = source.readString();
        this.resultExtras = source.readBundle();
        this.abortBroadcast = source.readByte() != 0;
        this.finished = source.readByte() != 0;
        this.broadcastToken = source.readString();
    }

    protected PendingResultData(Parcel in) {
        this.type = in.readInt();
        this.orderedHint = in.readByte() != 0;
        this.initialStickyHint = in.readByte() != 0;
        this.token = in.readStrongBinder();
        this.sendingUser = in.readInt();
        this.flags = in.readInt();
        this.resultCode = in.readInt();
        this.resultData = in.readString();
        this.resultExtras = in.readBundle();
        this.abortBroadcast = in.readByte() != 0;
        this.finished = in.readByte() != 0;
        this.broadcastToken = in.readString();
    }

    public static final Parcelable.Creator<PendingResultData> CREATOR = new Parcelable.Creator<PendingResultData>() {
        @Override
        public PendingResultData createFromParcel(Parcel source) {
            return new PendingResultData(source);
        }

        @Override
        public PendingResultData[] newArray(int size) {
            return new PendingResultData[size];
        }
    };

    @Override
    public String toString() {
        return "PendingResultData{" +
                "mType=" + type +
                ", mOrderedHint=" + orderedHint +
                ", mInitialStickyHint=" + initialStickyHint +
                ", mToken=" + token +
                ", mSendingUser=" + sendingUser +
                ", mFlags=" + flags +
                ", mResultCode=" + resultCode +
                ", mResultData='" + resultData + '\'' +
                ", mResultExtras=" + resultExtras +
                ", mAbortBroadcast=" + abortBroadcast +
                ", mFinished=" + finished +
                '}';
    }
}
