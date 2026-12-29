package com.pcptoolkit.sandbox.mirror.android.content;

import android.accounts.Account;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;

@MirrorClassName("android.content.SyncInfo")
public interface SyncInfo {
    @MirrorConstructor
    SyncInfo _new(int int0, Account Account1, String String2, long long3);
}
