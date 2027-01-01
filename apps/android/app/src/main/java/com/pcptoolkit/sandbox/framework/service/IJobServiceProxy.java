package com.pcptoolkit.sandbox.framework.service;

import android.app.job.JobInfo;
import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.app.job.MirrorIJobSchedulerStub;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethods;
import com.pcptoolkit.sandbox.utils.Slog;


public class IJobServiceProxy extends BinderInvocationStub {
    public static final String TAG = "JobServiceStub";

    private static int findJobInfoArgIndex(Object[] args) {
        if (args == null) return -1;
        for (int i = 0; i < args.length; i++) {
            if (args[i] instanceof JobInfo) return i;
        }
        return -1;
    }

    public IJobServiceProxy() {
        super(MirrorServiceManager.get().getService(Context.JOB_SCHEDULER_SERVICE));
    }

    @Override
    protected Object getWho() {
        IBinder jobScheduler = MirrorServiceManager.get().getService("jobscheduler");
        return MirrorIJobSchedulerStub.get().asInterface(jobScheduler);
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.JOB_SCHEDULER_SERVICE);
    }

    private static Object submit(Object who, Method method, Object[] args) throws Throwable {
        if (SandboxActivityThread.getAppConfig() == null) return method.invoke(who, args);
        int index = findJobInfoArgIndex(args);
        if (index < 0) return 0;
        // This protocol uses the default scheduler namespace only. Do not
        // register jobs we cannot later query or cancel safely.
        for (int i = 0; i < index; i++) {
            if (args[i] instanceof String && !((String) args[i]).isEmpty()) return 0;
        }
        try {
            JobInfo proxy = SandboxEngine.getSandboxJobManager().schedule((JobInfo) args[index]);
            if (proxy == null) return 0;
            args[index] = proxy;
            return method.invoke(who, args);
        } catch (Exception error) {
            Slog.w(TAG, "Sandbox job submission failed", error);
            return 0;
        }
    }

    @ProxyMethods({"schedule", "enqueue"})
    public static class ScheduleJob extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return submit(who, method, args);
        }
    }

    @ProxyMethod("cancel")
    public static class Cancel extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (SandboxActivityThread.getAppConfig() == null) return method.invoke(who, args);
            if (args != null && args.length > 0) {
                // Newer Android versions may include a namespace before the job ID.
                for (Object arg : args) {
                    if (arg instanceof String && !((String) arg).isEmpty()) return null;
                }
                for (Object arg : args) {
                    if (arg instanceof Integer) {
                        SandboxEngine.getSandboxJobManager().cancel(
                                SandboxActivityThread.getAppConfig().processName, (Integer) arg);
                        break;
                    }
                }
            }
            return null;
        }
    }

    @ProxyMethod("cancelAll")
    public static class CancelAll extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (SandboxActivityThread.getAppConfig() == null) return method.invoke(who, args);
            if (args != null) {
                for (Object arg : args) {
                    if (arg instanceof String && !((String) arg).isEmpty()) return null;
                }
            }
            SandboxEngine.getSandboxJobManager().cancelAll(SandboxActivityThread.getAppConfig().processName);
            return null;
        }
    }

    @ProxyMethod("cancelAllInAllNamespaces")
    public static class CancelAllInAllNamespaces extends MethodHook {
        @Override protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (SandboxActivityThread.getAppConfig() == null) return method.invoke(who, args);
            SandboxEngine.getSandboxJobManager().cancelAll(SandboxActivityThread.getAppConfig().processName);
            return null;
        }
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }
}
