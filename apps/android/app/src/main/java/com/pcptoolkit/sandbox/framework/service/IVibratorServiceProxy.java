package com.pcptoolkit.sandbox.framework.service;

import android.content.Context;
import android.os.IBinder;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.os.MirrorIVibratorManagerServiceStub;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.mirror.com.android.internal.os.MirrorIVibratorServiceStub;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


public class IVibratorServiceProxy extends BinderInvocationStub {
    private static String NAME;
    static {
        if (BuildCompat.isS()) {
            NAME = "vibrator_manager";
        } else {
            NAME = Context.VIBRATOR_SERVICE;
        }
    }

    public IVibratorServiceProxy() {
        super(MirrorServiceManager.get().getService(NAME));
    }

    @Override
    protected Object getWho() {
        IBinder service = MirrorServiceManager.get().getService(NAME);
        if (BuildCompat.isS()) {
            return MirrorIVibratorManagerServiceStub.get().asInterface(service);
        }
        return MirrorIVibratorServiceStub.get().asInterface(service);
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(NAME);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        MethodParameterUtils.replaceFirstUid(args);
        MethodParameterUtils.replaceFirstAppPkg(args);
        return super.invoke(proxy, method, args);
    }
}
