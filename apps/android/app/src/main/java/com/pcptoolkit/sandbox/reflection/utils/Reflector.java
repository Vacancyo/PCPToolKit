package com.pcptoolkit.sandbox.reflection.utils;



import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

public class Reflector {
    public static final String LOG_TAG ="Reflector";
    
    protected Class<?> type;
    protected Object caller;
    protected Constructor<?> constructor;
    protected Field field;
    protected Method method;
    
    
    public static Reflector on(String name) throws Exception {
        return on(name, true, Reflector.class.getClassLoader());
    }
    
    public static Reflector on(String name, boolean initialize) throws Exception {
        return on(name, initialize, Reflector.class.getClassLoader());
    }
    
    public static Reflector on(String name, boolean initialize, ClassLoader loader) throws Exception {
        try {
            return on(Class.forName(name, initialize, loader));
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }
    
    public static Reflector on(Class<?> type) {
        Reflector reflector = new Reflector();
        reflector.type = type;
        return reflector;
    }
    
    public static Reflector with(Object caller) throws Exception {
        return on(caller.getClass()).bind(caller);
    }
    
    protected Reflector() {
    
    }
    
    public Reflector constructor(Class<?>... parameterTypes) throws Exception {
        try {
            constructor = type.getDeclaredConstructor(parameterTypes);
            constructor.setAccessible(true);
            field = null;
            method = null;
            return this;
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }
    
    @SuppressWarnings("unchecked")
    public <R> R newInstance(Object... initargs) throws Exception {
        if (constructor == null) {
            throw new Exception("Constructor was null!");
        }
        try {
            return (R) constructor.newInstance(initargs);
        } catch (InvocationTargetException e) {
            throw new Exception("Oops!", e.getTargetException());
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }
    
    protected Object checked(Object caller) throws Exception {
        if (caller == null || type.isInstance(caller)) {
            return caller;
        }
        throw new Exception("Caller [" + caller + "] is not a instance of type [" + type + "]!");
    }
    
    protected void check(Object caller, Member member, String name) throws Exception {
        if (member == null) {
            throw new Exception(name + " was null!");
        }
        if (caller == null && !Modifier.isStatic(member.getModifiers())) {
            throw new Exception("Need a caller!");
        }
        checked(caller);
    }
    
    public Reflector bind(Object caller) throws Exception {
        this.caller = checked(caller);
        return this;
    }
    
    public Reflector unbind() {
        caller = null;
        return this;
    }
    
    public Reflector field(String name) throws Exception {
        try {
            field = findField(name);
            field.setAccessible(true);
            constructor = null;
            method = null;
            return this;
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }

    public Field getField() {
        return field;
    }

    protected Field findField(String name) throws NoSuchFieldException {
        try {
            return type.getField(name);
        } catch (NoSuchFieldException e) {
            for (Class<?> cls = type; cls != null; cls = cls.getSuperclass()) {
                try {
                    return cls.getDeclaredField(name);
                } catch (NoSuchFieldException ex) {
                    
                }
            }
            throw e;
        }
    }
    
    public <R> R get() throws Exception {
        return get(caller);
    }
    
    @SuppressWarnings("unchecked")
    public <R> R get(Object caller) throws Exception {
        check(caller, field, "Field");
        try {
            return (R) field.get(caller);
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }
    
    public Reflector set(Object value) throws Exception {
        return set(caller, value);
    }
    
    public Reflector set(Object caller, Object value) throws Exception {
        check(caller, field, "Field");
        try {
            field.set(caller, value);
            return this;
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }
    
    public Reflector method(String name, Class<?>... parameterTypes) throws Exception {
        try {
            method = findMethod(name, parameterTypes);
            method.setAccessible(true);
            constructor = null;
            field = null;
            return this;
        } catch (NoSuchMethodException e) {
            throw new Exception("Oops!", e);
        }
    }

    public Method getMethod() {
        return method;
    }

    protected Method findMethod(String name, Class<?>... parameterTypes) throws NoSuchMethodException {
        try {
            return type.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException e) {
            for (Class<?> cls = type; cls != null; cls = cls.getSuperclass()) {
                try {
                    return cls.getDeclaredMethod(name, parameterTypes);
                } catch (NoSuchMethodException ex) {
                    
                }
            }
            throw e;
        }
    }
    
    public <R> R call(Object... args) throws Exception {
        return callByCaller(caller, args);
    }
    
    @SuppressWarnings("unchecked")
    public <R> R callByCaller(Object caller, Object... args) throws Exception {
        check(caller, method, "Method");
        try {
            return (R) method.invoke(caller, args);
        } catch (InvocationTargetException e) {
            throw new Exception("Oops!", e.getTargetException());
        } catch (Throwable e) {
            throw new Exception("Oops!", e);
        }
    }
    
    public static class QuietReflector extends Reflector {
        
        protected Throwable ignored;
    
        public static QuietReflector on(String name) {
            return on(name, true, QuietReflector.class.getClassLoader());
        }
    
        public static QuietReflector on(String name, boolean initialize) {
            return on(name, initialize, QuietReflector.class.getClassLoader());
        }
    
        public static QuietReflector on(String name, boolean initialize, ClassLoader loader) {
            Class<?> cls = null;
            try {
                cls = Class.forName(name, initialize, loader);
                return on(cls, null);
            } catch (Throwable e) {

                return on(cls, e);
            }
        }
    
        public static QuietReflector on(Class<?> type) {
            return on(type, (type == null) ? new Exception("Type was null!") : null);
        }
    
        private static QuietReflector on(Class<?> type, Throwable ignored) {
            QuietReflector reflector = new QuietReflector();
            reflector.type = type;
            reflector.ignored = ignored;
            return reflector;
        }
    
        public static QuietReflector with(Object caller) {
            if (caller == null) {
                return on((Class<?>) null);
            }
            return on(caller.getClass()).bind(caller);
        }
        
        protected QuietReflector() {
            
        }
    
        public Throwable getIgnored() {
            return ignored;
        }
    
        protected boolean skip() {
            return skipAlways() || ignored != null;
        }
        
        protected boolean skipAlways() {
            return type == null;
        }
    
        @Override
        public QuietReflector constructor(Class<?>... parameterTypes) {
            if (skipAlways()) {
                return this;
            }
            try {
                ignored = null;
                super.constructor(parameterTypes);
            } catch (Throwable e) {
                ignored = e;

            }
            return this;
        }
    
        @Override
        public <R> R newInstance(Object... initargs) {
            if (skip()) {
                return null;
            }
            try {
                ignored = null;
                return super.newInstance(initargs);
            } catch (Throwable e) {
                ignored = e;

            }
            return null;
        }
    
        @Override
        public QuietReflector bind(Object obj) {
            if (skipAlways()) {
                return this;
            }
            try {
                ignored = null;
                super.bind(obj);
            } catch (Throwable e) {
                ignored = e;

            }
            return this;
        }
    
        @Override
        public QuietReflector unbind() {
            super.unbind();
            return this;
        }
    
        @Override
        public QuietReflector field(String name) {
            if (skipAlways()) {
                return this;
            }
            try {
                ignored = null;
                super.field(name);
            } catch (Throwable e) {
                ignored = e;

            }
            return this;
        }
    
        @Override
        public <R> R get() {
            if (skip()) {
                return null;
            }
            try {
                ignored = null;
                return super.get();
            } catch (Throwable e) {
                ignored = e;

            }
            return null;
        }
    
        @Override
        public <R> R get(Object caller) {
            if (skip()) {
                return null;
            }
            try {
                ignored = null;
                return super.get(caller);
            } catch (Throwable e) {
                ignored = e;

            }
            return null;
        }
    
        @Override
        public QuietReflector set(Object value) {
            if (skip()) {
                return this;
            }
            try {
                ignored = null;
                super.set(value);
            } catch (Throwable e) {
                ignored = e;

            }
            return this;
        }
    
        @Override
        public QuietReflector set(Object caller, Object value) {
            if (skip()) {
                return this;
            }
            try {
                ignored = null;
                super.set(caller, value);
            } catch (Throwable e) {
                ignored = e;

            }
            return this;
        }
    
        @Override
        public QuietReflector method(String name, Class<?>... parameterTypes) {
            if (skipAlways()) {
                return this;
            }
            try {
                ignored = null;
                super.method(name, parameterTypes);
            } catch (Throwable e) {
                ignored = e;

            }
            return this;
        }
    
        @Override
        public <R> R call(Object... args)  {
            if (skip()) {
                return null;
            }
            try {
                ignored = null;
                return super.call(args);
            } catch (Throwable e) {
                ignored = e;

            }
            return null;
        }
    
        @Override
        public <R> R callByCaller(Object caller, Object... args) {
            if (skip()) {
                return null;
            }
            try {
                ignored = null;
                return super.callByCaller(caller, args);
            } catch (Throwable e) {
                ignored = e;

            }
            return null;
        }
    }

    public static Method findMethodByFirstName(Class<?> clazz, String methodName) {
        for (Method declaredMethod : clazz.getDeclaredMethods()) {
            if (methodName.equals(declaredMethod.getName())) {
                return declaredMethod;
            }
        }
        return null;
    }
}
