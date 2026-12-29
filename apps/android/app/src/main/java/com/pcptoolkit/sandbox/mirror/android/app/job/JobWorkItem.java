package com.pcptoolkit.sandbox.mirror.android.app.job;

import android.content.Intent;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethod;

@MirrorClassName("android.app.job.JobWorkItem")
public interface JobWorkItem {
    @MirrorConstructor
    JobWorkItem _new(Intent Intent0);

    @MirrorField
    int mDeliveryCount();

    @MirrorField
    Object mGrants();

    @MirrorField
    int mWorkId();

    @MirrorMethod
    Intent getIntent();
}
