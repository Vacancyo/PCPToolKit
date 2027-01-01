package com.pcptoolkit.sandbox.reflection;

import java.lang.annotation.Annotation;
import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.reflection.annotation.MirrorClass;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassName;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorClassNameNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructor;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorConstructorNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorField;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorFieldCheckNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorFieldNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorFieldSetNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorMethodCheckNotProcess;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClass;
import com.pcptoolkit.sandbox.reflection.annotation.MirrorParamClassName;
import com.pcptoolkit.sandbox.reflection.utils.Reflector;


@SuppressWarnings("unchecked")
public class SandboxReflection {
    public static boolean DEBUG = false;
    private static final Map<Class<?>, Object> proxyCache = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Object> proxyWithExceptionCache = new ConcurrentHashMap<>();

    
    // Mirror methods belong to fixed generated interfaces. Cache only unbound
    // reflection metadata; never retain a caller/game object in this map.
    private static final Map<Class<?>, Map<Method, Reflector>> members = new ConcurrentHashMap<>();

    private interface MemberResolver { Reflector resolve() throws Throwable; }

    private static Reflector member(Class<?> target, Method method, MemberResolver resolver) throws Throwable {
        Map<Method, Reflector> members = SandboxReflection.members.computeIfAbsent(target, key -> new ConcurrentHashMap<>());
        Reflector cached = members.get(method);
        if (cached != null) return cached;
        Reflector resolved = resolver.resolve();
        Reflector existing = members.putIfAbsent(method, resolved);
        return existing == null ? resolved : existing;
    }





    public static <T> T create(Class<T> clazz, final Object caller, boolean withException) {
        try {
            T proxy = getProxy(clazz, caller, withException);
            if (proxy != null)
                return proxy;
            final WeakReference<Object> weakCaller = caller == null ? null : new WeakReference<>(caller);

            final Class<?> aClass = getClassNameByMirrorClass(clazz);
            Object o = Proxy.newProxyInstance(clazz.getClassLoader(), new Class[]{clazz}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                    String name = method.getName();
                    Class<?> returnType = method.getReturnType();

                    try {
                        boolean isStatic = weakCaller == null;

                        Object callerByWeak = isStatic ? null : weakCaller.get();

                        
                        MirrorField bField = method.getAnnotation(MirrorField.class);
                        MirrorFieldNotProcess bFieldNotProcess = method.getAnnotation(MirrorFieldNotProcess.class);
                        if (bField != null || bFieldNotProcess != null) {
                            Object call;
                            Reflector on = member(aClass, method, () -> Reflector.on(aClass).field(method.getName()));
                            if (isStatic) {
                                call = on.get();
                            } else {
                                if (callerByWeak == null) {
                                    return generateNullValue(returnType);
                                }
                                call = on.get(callerByWeak);
                            }
                            return call;
                        }

                        
                        MirrorFieldSetNotProcess bFieldSetNotProcess = method.getAnnotation(MirrorFieldSetNotProcess.class);
                        if (bFieldSetNotProcess != null) {
                            
                            final String fieldName = name.substring("_set_".length());
                            Reflector on = member(aClass, method, () -> Reflector.on(aClass).field(fieldName));
                            if (isStatic) {
                                on.set(args[0]);
                            } else {
                                if (callerByWeak == null) {
                                    return 0;
                                }
                                on.set(callerByWeak, args[0]);
                            }
                            return 0;
                        }

                        
                        MirrorFieldCheckNotProcess bFieldCheckNotProcess = method.getAnnotation(MirrorFieldCheckNotProcess.class);
                        if (bFieldCheckNotProcess != null) {
                            
                            final String fieldName = name.substring("_check_".length());
                            try {
                                Reflector on = Reflector.on(aClass).field(fieldName);
                                return on.getField();
                            } catch (Throwable ignored) {
                                return null;
                            }
                        }


                        
                        MirrorMethodCheckNotProcess bMethodCheckNotProcess = method.getAnnotation(MirrorMethodCheckNotProcess.class);
                        if (bMethodCheckNotProcess != null) {
                            
                            final String methodName = name.substring("_check_".length());
                            try {
                                return Reflector.on(aClass).method(methodName, getParamClass(method)).getMethod();
                            } catch (Throwable ignored) {
                                return null;
                            }
                        }

                        
                        MirrorConstructor bConstructor = method.getAnnotation(MirrorConstructor.class);
                        MirrorConstructorNotProcess bConstructorNotProcess = method.getAnnotation(MirrorConstructorNotProcess.class);
                        if (bConstructor != null || bConstructorNotProcess != null) {
                            Reflector on = member(aClass, method, () -> Reflector.on(aClass).constructor(getParamClass(method)));
                            return on.newInstance(args);
                        }

                        Object call;
                        Reflector on = member(aClass, method, () -> Reflector.on(aClass).method(method.getName(), getParamClass(method)));
                        if (isStatic) {
                            call = on.call(args);
                        } else {
                            if (callerByWeak == null) {
                                return generateNullValue(returnType);
                            }
                            call = on.callByCaller(callerByWeak, args);
                        }
                        return call;
                    } catch (Throwable throwable) {
                        if (DEBUG) {
                            if (throwable.getCause() != null) {
                                throwable.getCause().printStackTrace();
                            } else {
                                throwable.printStackTrace();
                            }
                        }
                        if (throwable instanceof ReflectionNullPointerException) {
                            throw new NullPointerException(throwable.getMessage());
                        }
                        if (withException) {
                            throw throwable;
                        }
                    }

                    return generateNullValue(returnType);
                }
            });

            if (caller == null) {
                if (withException) {
                    Object existing = proxyWithExceptionCache.putIfAbsent(clazz, o);
                    if (existing != null) return (T) existing;
                } else {
                    Object existing = proxyCache.putIfAbsent(clazz, o);
                    if (existing != null) return (T) existing;
                }
            }
            return (T) o;
        } catch (ClassNotFoundException e) {
            e.printStackTrace();
        }
        return null;
    }

    private static <T> T getProxy(Class<T> clazz, final Object caller, boolean withException) {
        try {
            if (caller == null) {
                Object o;
                if (withException) {
                    o = proxyWithExceptionCache.get(clazz);
                } else {
                    o = proxyCache.get(clazz);
                }
                if (o != null) {
                    return (T) o;
                }
            }
        } catch (Throwable ignore) {
        }
        return null;
    }

    private static Class<?>[] getParamClass(Method method) throws Throwable {
        Annotation[][] parameterAnnotations = method.getParameterAnnotations();
        Class<?>[] parameterTypes = method.getParameterTypes();
        Class<?>[] param = new Class[parameterTypes.length];

        for (int i = 0; i < parameterTypes.length; i++) {
            Annotation[] parameterAnnotation = parameterAnnotations[i];
            boolean found = false;
            for (Annotation annotation : parameterAnnotation) {
                if (annotation instanceof MirrorParamClassName) {
                    found = true;
                    param[i] = Class.forName(((MirrorParamClassName) annotation).value());
                    break;
                } else if (annotation instanceof MirrorParamClass) {
                    found = true;
                    param[i] = ((MirrorParamClass) annotation).value();
                    break;
                }
            }

            if (!found) {
                param[i] = parameterTypes[i];
            }
        }
        return param;
    }

    private static Class<?> getClassNameByMirrorClass(Class<?> clazz) throws ClassNotFoundException {
        MirrorClass bClass = clazz.getAnnotation(MirrorClass.class);
        MirrorClassName bClassName = clazz.getAnnotation(MirrorClassName.class);
        MirrorClassNameNotProcess bClassNameNotProcess = clazz.getAnnotation(MirrorClassNameNotProcess.class);
        if (bClass == null && bClassName == null && bClassNameNotProcess == null) {
            throw new RuntimeException("Not found @MirrorClass, @MirrorClassName or @MirrorClassNameNotProcess");
        }

        if (bClass != null) {
            return bClass.value();
        } else if (bClassName != null) {
            return Class.forName(bClassName.value());
        } else {
            return Class.forName(bClassNameNotProcess.value());
        }
    }

    private static Object generateNullValue(Class<?> returnType) {
        if (returnType == void.class) {
            return 0;
        }
        if (returnType.isPrimitive()) {
            throw new ReflectionNullPointerException("value is null!");
        }
        return null;
    }
}
