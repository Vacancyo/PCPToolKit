package com.pcptoolkit.sandbox.mirror.android.app.job;

import android.content.ComponentName;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;

@MirrorClassName("android.app.job.JobInfo")
public interface JobInfo {
    @MirrorField
    long flexMillis();

    @MirrorField
    long intervalMillis();

    @MirrorField
    int jobId();

    @MirrorField
    ComponentName service();
}
