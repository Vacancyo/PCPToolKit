package com.pcptoolkit.sandbox.mirror.android.content;

import android.os.Bundle;
import android.os.IBinder;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClassName;

@MirrorClassName("android.content.BroadcastReceiver")
public interface BroadcastReceiver {
    @MirrorMethod
    android.content.BroadcastReceiver.PendingResult getPendingResult();

    @MirrorMethod
    void setPendingResult(@MirrorParamClassName("android.content.BroadcastReceiver$PendingResult") Object pendingResult);

    @MirrorClassName("android.content.BroadcastReceiver$PendingResult")
    interface PendingResultM {
        @MirrorConstructor
        android.content.BroadcastReceiver.PendingResult _new(int resultCode, String resultData, Bundle resultExtras, int type,
                              boolean ordered, boolean sticky, IBinder token, int userId, int flags);

        @MirrorField
        boolean mAbortBroadcast();

        @MirrorField
        boolean mFinished();

        @MirrorField
        int mFlags();

        @MirrorField
        boolean mInitialStickyHint();

        @MirrorField
        boolean mOrderedHint();

        @MirrorField
        int mResultCode();

        @MirrorField
        String mResultData();

        @MirrorField
        Bundle mResultExtras();

        @MirrorField
        int mSendingUser();

        @MirrorField
        IBinder mToken();

        @MirrorField
        int mType();
    }

    @MirrorClassName("android.content.BroadcastReceiver$PendingResult")
    interface PendingResult {
        @MirrorConstructor
        android.content.BroadcastReceiver.PendingResult _new(int resultCode, String resultData, Bundle resultExtras, int type,
                                                             boolean ordered, boolean sticky, IBinder token, int userId);

        @MirrorField
        boolean mAbortBroadcast();

        @MirrorField
        boolean mFinished();

        @MirrorField
        boolean mInitialStickyHint();

        @MirrorField
        boolean mOrderedHint();

        @MirrorField
        int mResultCode();

        @MirrorField
        String mResultData();

        @MirrorField
        Bundle mResultExtras();

        @MirrorField
        int mSendingUser();

        @MirrorField
        IBinder mToken();

        @MirrorField
        int mType();
    }
}
