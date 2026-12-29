package com.pcptoolkit.sandbox.framework.service;

import android.app.ActivityManager;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityTaskManager;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityTaskManagerStub;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.mirror.android.util.MirrorSingleton;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.framework.hook.ScanClass;
import com.pcptoolkit.sandbox.compat.android.TaskDescriptionCompat;


@ScanClass(ActivityManagerCommonProxy.class)
public class IActivityTaskManagerProxy extends BinderInvocationStub {
    public static final String TAG = "ActivityTaskManager";

    public IActivityTaskManagerProxy() {
        super(MirrorServiceManager.get().getService("activity_task"));
    }

    @Override
    protected Object getWho() {
        return MirrorIActivityTaskManagerStub.get().asInterface(MirrorServiceManager.get().getService("activity_task"));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("activity_task");
        MirrorActivityTaskManager.get().getService();
        Object o = MirrorActivityTaskManager.get().IActivityTaskManagerSingleton();
        MirrorSingleton.get(o)._set_mInstance(MirrorIActivityTaskManagerStub.get().asInterface(this));
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    
    @ProxyMethod("setTaskDescription")
    public static class SetTaskDescription extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            ActivityManager.TaskDescription td = (ActivityManager.TaskDescription) args[1];
            args[1] = TaskDescriptionCompat.fix(td);
            return method.invoke(who, args);
        }
    }
}
