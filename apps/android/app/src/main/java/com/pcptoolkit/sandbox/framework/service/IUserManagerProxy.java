package com.pcptoolkit.sandbox.framework.service;

import android.content.Context;
import android.os.Bundle;

import java.lang.reflect.Method;
import java.util.ArrayList;

import com.pcptoolkit.sandbox.mirror.android.content.pm.MirrorUserInfo;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorIUserManagerStub;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethods;


public class IUserManagerProxy extends BinderInvocationStub {
    public IUserManagerProxy() {
        super(MirrorServiceManager.get().getService(Context.USER_SERVICE));
    }

    @Override
    protected Object getWho() {
        return MirrorIUserManagerStub.get().asInterface(MirrorServiceManager.get().getService(Context.USER_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.USER_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethods({"getApplicationRestrictions", "getApplicationRestrictionsForUser"})
    public static class GetApplicationRestrictions extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            // Privacy-first: never delegate per-app restrictions to the host.
            // Sandboxed apps normally do not have enterprise restrictions, and
            // Chromium-based browsers crash if the framework throws here.
            // Also covers the newer *ForUser variant with the same privacy behavior.
            return new Bundle();
        }
    }

    @ProxyMethod("getProfileParent")
    public static class GetProfileParent extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            Object sandboxUser = MirrorUserInfo.get()._new(SandboxActivityThread.getUserId(), "PCP Sandbox", MirrorUserInfo.get().FLAG_PRIMARY());
            return sandboxUser;
        }
    }

    @ProxyMethod("getUsers")
    public static class GetUsers extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            return new ArrayList<>();
        }
    }
}
