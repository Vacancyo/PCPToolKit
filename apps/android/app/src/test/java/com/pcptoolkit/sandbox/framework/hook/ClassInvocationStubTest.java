package com.pcptoolkit.sandbox.framework.hook;

import org.junit.Test;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

public class ClassInvocationStubTest {
    public interface Target {
        int value();
        void fail();
    }
    public static final class Base implements Target {
        public int value() { return 1; }
        public void fail() { throw new IllegalStateException("original"); }
    }
    public static final class Hook extends ClassInvocationStub {
        Target target = new Base();
        int publications;
        int observed;
        @Override protected Object getWho() { return target; }
        @Override protected void inject(Object base, Object proxy) {
            target = (Target) proxy;
            publications++;
            observed = target.value();
        }
        @Override public boolean isBadEnv() { return false; }
        @Override protected void onBindMethod() {
            addMethodHook("value", new MethodHook() {
                @Override protected boolean isEnable() { return true; }
                @Override protected Object hook(Object who, Method method, Object[] args) { return 7; }
            });
        }
    }
    @Test public void hooksBoundBeforePublicationAndNoSelfWrapping() {
        Hook hook = new Hook();
        hook.injectHook();
        assertEquals(7, hook.observed);
        hook.injectHook();
        assertEquals(1, hook.publications);
        assertEquals(7, hook.target.value());
    }
    @Test public void originalExceptionIsPreserved() {
        Hook hook = new Hook();
        hook.injectHook();
        IllegalStateException error = assertThrows(IllegalStateException.class, hook.target::fail);
        assertEquals("original", error.getMessage());
    }

    public interface MultiTarget {
        int first();
        int second();
    }

    public static class MultiBase implements MultiTarget {
        @Override public int first() { return 1; }
        @Override public int second() { return 2; }
    }

    public static class MultiHook extends ClassInvocationStub {
        MultiTarget target = new MultiBase();
        @Override protected Object getWho() { return target; }
        @Override protected void inject(Object base, Object proxy) { target = (MultiTarget) proxy; }
        @Override public boolean isBadEnv() { return false; }

        @ProxyMethods({"first", "second"})
        public static class Both extends MethodHook {
            private int invocations;
            @Override protected boolean isEnable() { return true; }
            @Override protected Object hook(Object who, Method method, Object[] args) {
                // The framework creates a separate hook instance for each name.
                return ++invocations;
            }
        }
    }

    @Test public void multipleNamesAreBoundWithIndependentHookInstances() {
        MultiHook hook = new MultiHook();
        hook.injectHook();
        assertEquals(1, hook.target.first());
        assertEquals(2, hook.target.first());
        assertEquals(1, hook.target.second());
        assertEquals(2, hook.target.second());
    }
}
