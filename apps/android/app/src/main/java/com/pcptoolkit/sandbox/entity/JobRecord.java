package com.pcptoolkit.sandbox.entity;

import android.app.job.JobInfo;
import android.app.job.JobService;
import android.content.pm.ServiceInfo;
import android.os.Parcel;
import android.os.Parcelable;



public class JobRecord implements Parcelable {

    public JobInfo jobInfo;
    public ServiceInfo serviceInfo;

    public JobService jobService;

    public JobRecord() {
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeParcelable(this.jobInfo, flags);
        dest.writeParcelable(this.serviceInfo, flags);
    }

    protected JobRecord(Parcel in) {
        this.jobInfo = in.readParcelable(JobInfo.class.getClassLoader());
        this.serviceInfo = in.readParcelable(ServiceInfo.class.getClassLoader());
    }

    public static final Creator<JobRecord> CREATOR = new Creator<JobRecord>() {
        @Override
        public JobRecord createFromParcel(Parcel source) {
            return new JobRecord(source);
        }

        @Override
        public JobRecord[] newArray(int size) {
            return new JobRecord[size];
        }
    };
}
