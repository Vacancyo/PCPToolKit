package com.pcptoolkit.sandbox.app.dispatcher;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.res.Configuration;

import java.util.HashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.entity.JobRecord;


public class AppJobServiceDispatcher {
    private static final AppJobServiceDispatcher INSTANCE = new AppJobServiceDispatcher();
    private final Map<Integer, JobRecord> jobRecords = new HashMap<>();

    public static AppJobServiceDispatcher get() {
        return INSTANCE;
    }

    public boolean onStartJob(JobParameters params) {
        try {
            JobService jobService = getJobService(params.getJobId());
            if (jobService == null)
                return false;
            return jobService.onStartJob(params);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    public boolean onStopJob(JobParameters params) {
        JobRecord record;
        synchronized (jobRecords) { record = jobRecords.remove(params.getJobId()); }
        if (record == null || record.jobService == null) return false;
        try {
            return record.jobService.onStopJob(params);
        } finally {
            record.jobService.onDestroy();
        }
    }

    public void onConfigurationChanged(Configuration newConfig) {
        for (JobRecord jobRecord : jobRecords.values()) {
            if (jobRecord.jobService != null) {
                jobRecord.jobService.onConfigurationChanged(newConfig);
            }
        }
    }

    public void onDestroy() {
        java.util.List<JobRecord> snapshot;
        synchronized (jobRecords) {
            snapshot = new java.util.ArrayList<>(jobRecords.values());
            jobRecords.clear();
        }
        for (JobRecord record : snapshot) {
            try {
                if (record.jobService != null) record.jobService.onDestroy();
            } catch (RuntimeException error) {
                error.printStackTrace();
            }
        }
    }

    public void onLowMemory() {
        for (JobRecord jobRecord : jobRecords.values()) {
            if (jobRecord.jobService != null) {
                jobRecord.jobService.onLowMemory();
            }
        }
    }

    public void onTrimMemory(int level) {
        for (JobRecord jobRecord : jobRecords.values()) {
            if (jobRecord.jobService != null) {
                jobRecord.jobService.onTrimMemory(level);
            }
        }
    }

    JobService getJobService(int jobId) {
        synchronized (jobRecords) {
            JobRecord jobRecord = jobRecords.get(jobId);
            if (jobRecord != null && jobRecord.jobService != null) {
                return jobRecord.jobService;
            }
            try {
                JobRecord record = SandboxEngine.getSandboxJobManager().queryJobRecord(SandboxEngine.getAppProcessName(), jobId);
                if (record == null || record.serviceInfo == null) return null;
                record.jobService = SandboxEngine.currentActivityThread().createJobService(record.serviceInfo);
                if (record.jobService == null)
                    return null;
                jobRecords.put(jobId, record);
                return record.jobService;
            } catch (Throwable t) {
                t.printStackTrace();
            }
            return null;
        }
    }
}
