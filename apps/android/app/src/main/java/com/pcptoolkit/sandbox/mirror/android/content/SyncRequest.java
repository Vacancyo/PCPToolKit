package com.pcptoolkit.sandbox.mirror.android.content;

import android.accounts.Account;
import android.os.Bundle;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.content.SyncRequest")
public interface SyncRequest {
    @MirrorField
    Account mAccountToSync();

    @MirrorField
    String mAuthority();

    @MirrorField
    Bundle mExtras();

    @MirrorField
    boolean mIsPeriodic();

    @MirrorField
    long mSyncFlexTimeSecs();

    @MirrorField
    long mSyncRunTimeSecs();
}
