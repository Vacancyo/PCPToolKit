package com.pcptoolkit.sandbox.framework.service;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.mirror.com.android.internal.telephony.MirrorITelephonyRegistryStub;
import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethods;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;


public class ITelephonyRegistryProxy extends BinderInvocationStub {
    public ITelephonyRegistryProxy() {
        super(MirrorServiceManager.get().getService("telephony.registry"));
    }

    @Override
    protected Object getWho() {
        return MirrorITelephonyRegistryStub.get().asInterface(MirrorServiceManager.get().getService("telephony.registry"));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("telephony.registry");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @ProxyMethods({"listenForSubscriber", "listen"})
    public static class ListenForTelephony extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceFirstAppPkg(args);
            return method.invoke(who, args);
        }
    }

    @ProxyMethods({"listenWithEventList", "listenWithEventListForSubscriber"})
    public static class ListenWithEvents extends MethodHook {

        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            MethodParameterUtils.replaceAllAppPkg(args);
            try {
                return method.invoke(who, args);
            } catch (Throwable t) {
                Throwable cause = t.getCause() != null ? t.getCause() : t;
                if (cause instanceof SecurityException || cause instanceof IllegalArgumentException) {
                    String msg = cause.getMessage();
                    if (msg == null
                            || msg.contains("listen")
                            || msg.contains("does not belong to")
                            || msg.contains("callingPackage")
                            || msg.contains("Calling uid")
                            || msg.contains("Uid ")) {
                        return null;
                    }
                }
                throw cause;
            }
        }
    }

}
