package com.pcptoolkit.sandbox.framework.client;

import android.app.job.JobInfo;
import android.os.RemoteException;

import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.core.system.ServiceManager;
import com.pcptoolkit.sandbox.core.system.am.IBJobManagerService;
import com.pcptoolkit.sandbox.entity.JobRecord;


public class SandboxJobManager extends SandboxServiceClient<IBJobManagerService> {
    private static final SandboxJobManager sJobManager = new SandboxJobManager();

    public static SandboxJobManager get() {
        return sJobManager;
    }

    @Override
    protected String getServiceName() {
        return ServiceManager.JOB_MANAGER;
    }

    public JobInfo schedule(JobInfo info) {
        try {
            return getService().schedule(info, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public JobRecord queryJobRecord(String processName, int jobId) {
        try {
            return getService().queryJobRecord(processName, jobId, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void cancelAll(String processName) {
        try {
            getService().cancelAll(processName, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public int cancel(String processName, int jobId) {
        try {
            return getService().cancel(processName, jobId, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return -1;
    }
}
