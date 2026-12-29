package com.pcptoolkit.sandbox.mirror.android.app.job;

import android.os.IBinder;
import android.os.PersistableBundle;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.job.JobParameters")
public interface JobParameters {
    @MirrorField
    IBinder callback();

    @MirrorField
    PersistableBundle extras();

    @MirrorField
    int jobId();
}
