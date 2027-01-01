package com.pcptoolkit.sandbox.core.system.am;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Binder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.mirror.android.app.job.MirrorJobInfo;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.system.SandboxProcessManagerService;
import com.pcptoolkit.sandbox.core.system.ISystemService;
import com.pcptoolkit.sandbox.core.system.ProcessRecord;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.entity.JobRecord;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.utils.Slog;

public class SandboxJobManagerService extends ISandboxJobManagerService.Stub implements ISystemService {
    private static final SandboxJobManagerService INSTANCE = new SandboxJobManagerService();
    private static final String TAG = "SandboxJobManager";
    // Android's underlying scheduler uses a host-wide ID space. Keep original
    // IDs for JobParameters compatibility, but reject collisions rather than
    // overwrite a host or unrelated guest job.
    private final Map<Integer, OwnedJob> jobs = new HashMap<>();

    public static SandboxJobManagerService get() { return INSTANCE; }

    @Override
    public JobInfo schedule(JobInfo info, int userId) {
        ProcessRecord caller = caller(userId);
        if (caller == null || info == null || info.getService() == null
                || !caller.getPackageName().equals(info.getService().getPackageName())) return null;
        Intent intent = new Intent().setComponent(info.getService());
        ResolveInfo resolved = SandboxPackageManagerService.get().resolveService(
                intent, PackageManager.GET_META_DATA, null, userId);
        if (resolved == null || resolved.serviceInfo == null) return null;
        ServiceInfo service = resolved.serviceInfo;
        ProcessRecord target = SandboxProcessManagerService.get().findProcessRecord(
                service.packageName, service.processName, userId);
        if (target == null) {
            target = SandboxProcessManagerService.get().startProcessLocked(
                    service.packageName, service.processName, userId, -1, Binder.getCallingPid());
        }
        if (target == null) return null;
        return register(caller, target, info, service);
    }

    private synchronized JobInfo register(ProcessRecord caller, ProcessRecord target, JobInfo info, ServiceInfo service) {
        if (!SandboxProcessManagerService.get().isCurrentLiveProcess(caller)
                || !SandboxProcessManagerService.get().isCurrentLiveProcess(target)) return null;
        final int id = info.getId();
        OwnedJob previous = jobs.get(id);
        if (previous != null && !previous.belongsTo(caller)) return null;
        if (previous != null && previous.target != target
                && !SandboxProcessManagerService.get().isCurrentLiveProcess(previous.target)) {
            cancelOwned(id, previous);
            if (jobs.containsKey(id)) return null;
            previous = null;
        }
        ComponentName proxy = new ComponentName(SandboxEngine.getHostPkg(),
                ProxyManifest.getProxyJobService(target.bpid));
        long identity = Binder.clearCallingIdentity();
        try {
            JobScheduler scheduler = scheduler();
            if (scheduler == null) return null;
            JobInfo actual = scheduler.getPendingJob(id);
            if (actual != null && (previous == null || !previous.proxy.equals(actual.getService()))) {
                Slog.w(TAG, "Rejecting conflicting host job ID " + id);
                return null;
            }
            // Moving a job to another service slot while a previous one is queued
            // can deliver old work against new metadata. Require cancellation first.
            if (actual != null && (previous.target != target || !proxy.equals(actual.getService()))) return null;
            JobRecord record = new JobRecord();
            record.jobInfo = info;
            record.serviceInfo = service;
            MirrorJobInfo.get(info)._set_service(proxy);
            jobs.put(id, new OwnedJob(target, proxy, record));
            return info;
        } catch (RuntimeException error) {
            Slog.w(TAG, "Unable to register job", error);
            return null;
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    @Override
    public synchronized JobRecord queryJobRecord(String processName, int jobId, int userId) {
        ProcessRecord caller = caller(userId);
        OwnedJob job = jobs.get(jobId);
        return caller != null && job != null && job.target == caller
                && caller.processName.equals(processName) ? job.record : null;
    }

    @Override
    public synchronized void cancelAll(String processName, int userId) {
        ProcessRecord caller = caller(userId);
        if (caller == null || !caller.processName.equals(processName)) return;
        for (Integer id : new ArrayList<>(jobs.keySet())) {
            OwnedJob job = jobs.get(id);
            if (job != null && job.belongsTo(caller)) cancelOwned(id, job);
        }
    }

    @Override
    public synchronized int cancel(String processName, int jobId, int userId) {
        ProcessRecord caller = caller(userId);
        OwnedJob job = jobs.get(jobId);
        if (caller == null || !caller.processName.equals(processName)
                || job == null || !job.belongsTo(caller)) return -1;
        cancelOwned(jobId, job);
        return jobId;
    }

    public synchronized void onProcessDied(ProcessRecord dead) {
        for (Integer id : new ArrayList<>(jobs.keySet())) {
            OwnedJob job = jobs.get(id);
            if (job != null && job.target == dead) cancelOwned(id, job);
        }
    }

    private void cancelOwned(int id, OwnedJob expected) {
        if (jobs.get(id) != expected) return;
        long identity = Binder.clearCallingIdentity();
        try {
            JobScheduler scheduler = scheduler();
            if (scheduler == null) return;
            JobInfo actual = scheduler.getPendingJob(id);
            if (actual != null && expected.proxy.equals(actual.getService())) scheduler.cancel(id);
            jobs.remove(id, expected);
        } catch (RuntimeException error) {
            Slog.w(TAG, "Unable to cancel sandbox job " + id, error);
        } finally {
            Binder.restoreCallingIdentity(identity);
        }
    }

    private static ProcessRecord caller(int userId) {
        ProcessRecord caller = SandboxProcessManagerService.get().findProcessByPid(Binder.getCallingPid());
        return caller != null && caller.userId == userId ? caller : null;
    }

    private static JobScheduler scheduler() {
        return (JobScheduler) SandboxEngine.getContext().getSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    @Override
    public void systemReady() {
        // Server restart loses transient job-to-process mappings. Remove only
        // jobs targeting the sandbox's dedicated proxy services.
        try {
            JobScheduler scheduler = scheduler();
            if (scheduler == null) return;
            for (JobInfo job : scheduler.getAllPendingJobs()) {
                ComponentName service = job.getService();
                if (service == null || !SandboxEngine.getHostPkg().equals(service.getPackageName())) continue;
                for (int slot = 0; slot < ProxyManifest.FREE_COUNT; slot++) {
                    if (ProxyManifest.getProxyJobService(slot).equals(service.getClassName())) {
                        scheduler.cancel(job.getId());
                        break;
                    }
                }
            }
        } catch (RuntimeException error) {
            Slog.w(TAG, "Unable to clean stale proxy jobs", error);
        }
    }

    private static final class OwnedJob {
        final ProcessRecord target;
        final ComponentName proxy;
        final JobRecord record;
        OwnedJob(ProcessRecord target, ComponentName proxy, JobRecord record) {
            this.target = target;
            this.proxy = proxy;
            this.record = record;
        }
        boolean belongsTo(ProcessRecord caller) {
            return target.userId == caller.userId && target.getPackageName().equals(caller.getPackageName());
        }
    }
}
