package com.pcptoolkit.sandbox.framework.service;

import android.os.IInterface;
import android.os.storage.StorageVolume;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.mirror.android.os.mount.MirrorIMountServiceStub;
import com.pcptoolkit.sandbox.mirror.android.os.storage.MirrorIStorageManagerStub;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.core.system.user.SandboxUserHandle;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


public class IStorageManagerProxy extends BinderInvocationStub {

    public IStorageManagerProxy() {
        super(MirrorServiceManager.get().getService("mount"));
    }

    @Override
    protected Object getWho() {
        IInterface mount;
        if (BuildCompat.isOreo()) {
            mount = MirrorIStorageManagerStub.get().asInterface(MirrorServiceManager.get().getService("mount"));
        } else {
            mount = MirrorIMountServiceStub.get().asInterface(MirrorServiceManager.get().getService("mount"));
        }
        return mount;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("mount");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("getVolumeList")
    public static class GetVolumeList extends MethodHook {

        private static Object invokeAsHost(Object who, Method method, Object[] args) throws Throwable {
            if (args != null && args.length >= 3) {
                args[0] = SandboxEngine.getHostUid();
                args[1] = SandboxEngine.getHostPkg();
            }
            if (args != null && args.length >= 4) {
                args[3] = SandboxUserHandle.getUserId(android.os.Process.myUid());
            }
            return method.invoke(who, args);
        }

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            if (args == null) {
                StorageVolume[] volumeList = SandboxEngine.getSandboxStorageManager().getVolumeList(SandboxActivityThread.getSandboxUid(), null, 0, SandboxActivityThread.getUserId());
                if (volumeList == null) {
                    return method.invoke(who, args);
                }
                return volumeList;
            }
            try {
                int uid = (int) args[0];
                String packageName = (String) args[1];
                int flags = (int) args[2];
                StorageVolume[] volumeList = SandboxEngine.getSandboxStorageManager().getVolumeList(uid, packageName, flags, SandboxActivityThread.getUserId());
                if (volumeList == null) {
                    return invokeAsHost(who, method, args);
                }
                return volumeList;
            } catch (Throwable t) {
                return invokeAsHost(who, method, args);
            }
        }
    }

    @ProxyMethod("mkdirs")
    public static class Mkdirs extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }
}
