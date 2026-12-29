package com.pcptoolkit.sandbox.framework.service.context;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.content.MirrorIContentServiceStub;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;


public class ContentServiceStub extends BinderInvocationStub {

    public ContentServiceStub() {
        super(MirrorServiceManager.get().getService("content"));
    }

    @Override
    protected Object getWho() {
        return MirrorIContentServiceStub.get().asInterface(MirrorServiceManager.get().getService("content"));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("content");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethod("registerContentObserver")
    public static class RegisterContentObserver extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }

    @ProxyMethod("notifyChange")
    public static class NotifyChange extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return 0;
        }
    }
}
