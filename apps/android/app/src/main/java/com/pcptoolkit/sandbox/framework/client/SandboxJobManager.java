package com.pcptoolkit.sandbox.framework.client;

import android.app.job.JobInfo;
import android.os.RemoteException;

import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.core.system.ServiceManager;
import com.pcptoolkit.sandbox.core.system.am.ISandboxJobManagerService;
import com.pcptoolkit.sandbox.entity.JobRecord;


public class SandboxJobManager extends SandboxServiceClient<ISandboxJobManagerService> {
    private static final SandboxJobManager INSTANCE = new SandboxJobManager();

    public static SandboxJobManager get() {
        return INSTANCE;
    }

    @Override
    protected String getServiceName() {
        return ServiceManager.JOB_MANAGER;
    }

    public JobInfo schedule(JobInfo info) {
        try {
            ISandboxJobManagerService service = getService();
            return service == null ? null : service.schedule(info, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public JobRecord queryJobRecord(String processName, int jobId) {
        try {
            ISandboxJobManagerService service = getService();
            return service == null ? null : service.queryJobRecord(processName, jobId, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void cancelAll(String processName) {
        try {
            ISandboxJobManagerService service = getService();
            if (service != null) service.cancelAll(processName, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    public int cancel(String processName, int jobId) {
        try {
            ISandboxJobManagerService service = getService();
            return service == null ? -1 : service.cancel(processName, jobId, SandboxActivityThread.getUserId());
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return -1;
    }
}
