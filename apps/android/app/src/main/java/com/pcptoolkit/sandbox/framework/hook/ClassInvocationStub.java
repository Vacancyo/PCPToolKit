package com.pcptoolkit.sandbox.framework.hook;

import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Collections;
import java.util.Map;

import com.pcptoolkit.sandbox.utils.MethodParameterUtils;


public abstract class ClassInvocationStub implements InvocationHandler, IInjectHook {
    public static final String TAG = ClassInvocationStub.class.getSimpleName();

    private Map<String, MethodHook> buildingHooks;
    private volatile Binding binding;

    private static final class Binding {
        final Object target;
        final Map<String, MethodHook> hooks;
        Binding(Object target, Map<String, MethodHook> hooks) {
            this.target = target;
            this.hooks = Collections.unmodifiableMap(hooks);
        }
    }
    private volatile Object proxyInvocation;
    private boolean onlyProxy;

    protected abstract Object getWho();

    protected abstract void inject(Object baseInvocation, Object proxyInvocation);

    protected void onBindMethod() {

    }

    protected Object getProxyInvocation() {
        return proxyInvocation;
    }

    protected Object getBase() {
        Binding current = binding;
        return current == null ? null : current.target;
    }

    protected void onlyProxy(boolean o) {
        onlyProxy = o;
    }

    @Override
    public synchronized void injectHook() {
        Object target = getWho();
        // Never wrap our own already published proxy again.
        if (target != null && target == proxyInvocation) return;
        
        if (target == null) {
            Log.d(TAG, "Hook skipped (no target): " + getClass().getSimpleName());
            return;
        }
        Object newProxy = Proxy.newProxyInstance(target.getClass().getClassLoader(),
                MethodParameterUtils.getAllInterface(target.getClass()), this);
        buildingHooks = new HashMap<>();
        try {
            onBindMethod();
            Class<?>[] declaredClasses = this.getClass().getDeclaredClasses();
            for (Class<?> declaredClass : declaredClasses) {
                initAnnotation(declaredClass);
            }
            ScanClass scanClass = this.getClass().getAnnotation(ScanClass.class);
            if (scanClass != null) {
                for (Class<?> aClass : scanClass.value()) {
                    for (Class<?> declaredClass : aClass.getDeclaredClasses()) {
                        initAnnotation(declaredClass);
                    }
                }
            }
            binding = new Binding(target, buildingHooks);
        } finally {
            buildingHooks = null;
        }
        proxyInvocation = newProxy;
        if (!onlyProxy) {
            inject(target, newProxy);
        }
    }

    protected void initAnnotation(Class<?> clazz) {
        ProxyMethod proxyMethod = clazz.getAnnotation(ProxyMethod.class);
        if (proxyMethod != null) {
            final String name = proxyMethod.value();
            if (name != null && !name.isEmpty()) {
                try {
                    addMethodHook(name, (MethodHook) clazz.newInstance());
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
        ProxyMethods proxyMethods = clazz.getAnnotation(ProxyMethods.class);
        if (proxyMethods != null) {
            String[] value = proxyMethods.value();
            for (String name : value) {
                try {
                    addMethodHook(name, (MethodHook) clazz.newInstance());
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        }
    }

    protected void addMethodHook(MethodHook methodHook) {
        addMethodHook(methodHook.getMethodName(), methodHook);
    }

    protected void addMethodHook(String name, MethodHook methodHook) {
        buildingHooks.put(name, methodHook);
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        Binding current = binding;
        Object base = current.target;
        MethodHook methodHook = current.hooks.get(method.getName());
        if (methodHook == null || !methodHook.isEnable()) {
            try {
                return method.invoke(base, args);
            } catch (InvocationTargetException e) {
                throw e.getCause() == null ? e : e.getCause();
            }
        }

        Object result = methodHook.beforeHook(base, method, args);
        if (result != null) {
            return result;
        }
        result = methodHook.hook(base, method, args);
        result = methodHook.afterHook(result);
        return result;
    }
}
