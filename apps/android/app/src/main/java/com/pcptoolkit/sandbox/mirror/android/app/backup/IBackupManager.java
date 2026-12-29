package com.pcptoolkit.sandbox.mirror.android.app.backup;

import android.os.IBinder;
import android.os.IInterface;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorStaticMethod;

@MirrorClassName("android.app.backup.IBackupManager")
public interface IBackupManager {
    @MirrorClassName("android.app.backup.IBackupManager$Stub")
    interface Stub {
        @MirrorStaticMethod
        IInterface asInterface(IBinder IBinder0);
    }
}
