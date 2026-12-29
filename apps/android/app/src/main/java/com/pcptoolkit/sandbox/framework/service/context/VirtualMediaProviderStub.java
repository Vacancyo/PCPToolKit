package com.pcptoolkit.sandbox.framework.service.context;

import android.net.Uri;
import android.os.IInterface;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.ClassInvocationStub;
import com.pcptoolkit.sandbox.media.SandboxMediaContract;
import com.pcptoolkit.sandbox.utils.AttributionSourceUtils;

public class VirtualMediaProviderStub extends ClassInvocationStub implements SandboxContentProvider {
    private IInterface mBase;

    @Override
    public IInterface wrapper(IInterface contentProviderProxy, String appPkg) {
        mBase = contentProviderProxy;
        injectHook();
        return (IInterface) getProxyInvocation();
    }

    @Override
    protected Object getWho() {
        return mBase;
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
    }

    @Override
    protected void onBindMethod() {
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if ("asBinder".equals(method.getName())) {
            return method.invoke(mBase, args);
        }

        AttributionSourceUtils.fixAttributionSourceInArgs(args);
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                Object arg = args[i];
                if (arg instanceof Uri) {
                    args[i] = SandboxMediaContract.toPrivateUri((Uri) arg, SandboxActivityThread.getUserId());
                }
            }
        }

        Object result = method.invoke(mBase, args);
        if (result instanceof Uri) {
            return SandboxMediaContract.toPublicUri((Uri) result);
        }
        return result;
    }
}
