package com.pcptoolkit.sandbox.framework.service;

import android.os.IInterface;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.hardware.display.MirrorDisplayManagerGlobal;
import com.pcptoolkit.sandbox.framework.hook.ClassInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.framework.hook.PkgMethodProxy;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;


public class IDisplayManagerProxy extends ClassInvocationStub {

    public IDisplayManagerProxy() {
    }

    @Override
    protected Object getWho() {
        return MirrorDisplayManagerGlobal.get(MirrorDisplayManagerGlobal.get().getInstance()).mDm();
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        Object dmg = MirrorDisplayManagerGlobal.get().getInstance();
        MirrorDisplayManagerGlobal.get(dmg)._set_mDm(getProxyInvocation());
    }

    @Override
    public boolean isBadEnv() {
        Object dmg = MirrorDisplayManagerGlobal.get().getInstance();
        IInterface mDm = MirrorDisplayManagerGlobal.get(dmg).mDm();
        return mDm != getProxyInvocation();
    }


    @ProxyMethod("createVirtualDisplay")
    public static class CreateVirtualDisplay extends MethodHook {

        @Override
        protected String getMethodName() {
            return "createVirtualDisplay";
        }

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }
}
