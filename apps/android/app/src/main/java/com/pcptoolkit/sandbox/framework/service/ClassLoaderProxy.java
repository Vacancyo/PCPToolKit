package com.pcptoolkit.sandbox.framework.service;

import android.content.Context;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.framework.hook.ClassInvocationStub;
import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import com.pcptoolkit.sandbox.utils.Slog;


public class ClassLoaderProxy extends ClassInvocationStub {
    private static final String TAG = "ClassLoaderProxy";
    
    
    private static final Map<String, Class<?>> sClassCache = new HashMap<>();
    
    
    
    
    private static final List<ClassLoader> sFallbackClassLoaders = new ArrayList<>();

    public ClassLoaderProxy() {
        super();
        initializeFallbackClassLoaders();
    }

    @Override
    protected Object getWho() {
        return null; 
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        
        Slog.d(TAG, "ClassLoader proxy injected");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    
    private void initializeFallbackClassLoaders() {
        try {
            
            Context hostContext = SandboxEngine.getContext();
            if (hostContext != null) {
                ClassLoader hostClassLoader = hostContext.getClassLoader();
                if (hostClassLoader != null) {
                    sFallbackClassLoaders.add(hostClassLoader);
                    Slog.d(TAG, "Added host class loader as fallback");
                }
            }
            
            
            ClassLoader systemClassLoader = ClassLoader.getSystemClassLoader();
            if (systemClassLoader != null) {
                sFallbackClassLoaders.add(systemClassLoader);
                Slog.d(TAG, "Added system class loader as fallback");
            }
            
            
            ClassLoader bootClassLoader = Object.class.getClassLoader();
            if (bootClassLoader != null) {
                sFallbackClassLoaders.add(bootClassLoader);
                Slog.d(TAG, "Added boot class loader as fallback");
            }
            
        } catch (Exception e) {
            Slog.w(TAG, "Failed to initialize fallback class loaders: " + e.getMessage());
        }
    }

    
    @ProxyMethod("loadClass")
    public static class LoadClass extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String className = (String) args[0];
            boolean resolve = args.length > 1 ? (Boolean) args[1] : false;
            
            
            if (sClassCache.containsKey(className)) {
                Slog.d(TAG, "ClassLoader: loadClass returning cached class: " + className);
                return sClassCache.get(className);
            }
            
            
            if (isProblematicClass(className)) {
                Slog.d(TAG, "ClassLoader: loadClass called for problematic class: " + className + ", returning null");
                return null;
            }
            
            try {
                
                Object result = method.invoke(who, args);
                if (result != null) {
                    
                    sClassCache.put(className, (Class<?>) result);
                    Slog.d(TAG, "ClassLoader: loadClass successful for: " + className);
                    return result;
                }
            } catch (Exception e) {
                Slog.w(TAG, "ClassLoader: loadClass failed for " + className + ", trying fallbacks: " + e.getMessage());
            }
            
            
            Class<?> fallbackResult = tryFallbackClassLoaders(className);
            if (fallbackResult != null) {
                sClassCache.put(className, fallbackResult);
                Slog.d(TAG, "ClassLoader: loadClass successful via fallback for: " + className);
                return fallbackResult;
            }
            
            
            Slog.w(TAG, "ClassLoader: loadClass failed for " + className + ", returning null");
            return null;
        }
    }

    
    @ProxyMethod("findClass")
    public static class FindClass extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String className = (String) args[0];
            
            
            if (sClassCache.containsKey(className)) {
                Slog.d(TAG, "ClassLoader: findClass returning cached class: " + className);
                return sClassCache.get(className);
            }
            
            
            if (isProblematicClass(className)) {
                Slog.d(TAG, "ClassLoader: findClass called for problematic class: " + className + ", returning null");
                return null;
            }
            
            try {
                
                Object result = method.invoke(who, args);
                if (result != null) {
                    
                    sClassCache.put(className, (Class<?>) result);
                    Slog.d(TAG, "ClassLoader: findClass successful for: " + className);
                    return result;
                }
            } catch (Exception e) {
                Slog.w(TAG, "ClassLoader: findClass failed for " + className + ", trying fallbacks: " + e.getMessage());
            }
            
            
            Class<?> fallbackResult = tryFallbackClassLoaders(className);
            if (fallbackResult != null) {
                sClassCache.put(className, fallbackResult);
                Slog.d(TAG, "ClassLoader: findClass successful via fallback for: " + className);
                return fallbackResult;
            }
            
            
            Slog.w(TAG, "ClassLoader: findClass failed for " + className + ", returning null");
            return null;
        }
    }

    
    @ProxyMethod("forName")
    public static class ForName extends MethodHook {
        @Override
        protected Object hook(Object who, Method method, Object[] args) throws Throwable {
            String className = (String) args[0];
            
            
            if (sClassCache.containsKey(className)) {
                Slog.d(TAG, "ClassLoader: forName returning cached class: " + className);
                return sClassCache.get(className);
            }
            
            
            if (isProblematicClass(className)) {
                Slog.d(TAG, "ClassLoader: forName called for problematic class: " + className + ", returning null");
                return null;
            }
            
            try {
                
                Object result = method.invoke(who, args);
                if (result != null) {
                    
                    sClassCache.put(className, (Class<?>) result);
                    Slog.d(TAG, "ClassLoader: forName successful for: " + className);
                    return result;
                }
            } catch (Exception e) {
                Slog.w(TAG, "ClassLoader: forName failed for " + className + ", trying fallbacks: " + e.getMessage());
            }
            
            
            Class<?> fallbackResult = tryFallbackClassLoaders(className);
            if (fallbackResult != null) {
                sClassCache.put(className, fallbackResult);
                Slog.d(TAG, "ClassLoader: forName successful via fallback for: " + className);
                return fallbackResult;
            }
            
            
            Slog.w(TAG, "ClassLoader: forName failed for " + className + ", returning null");
            return null;
        }
    }

    
    // No DEX replacement is performed here. The real class loader must report
    // missing or invalid files; an unrelated APK cannot restore a game's classes.

    private static Class<?> tryFallbackClassLoaders(String className) {
        for (ClassLoader fallbackLoader : sFallbackClassLoaders) {
            try {
                Class<?> result = fallbackLoader.loadClass(className);
                if (result != null) {
                    Slog.d(TAG, "Successfully loaded class " + className + " via fallback loader: " + fallbackLoader.getClass().getSimpleName());
                    return result;
                }
            } catch (Exception e) {
                
            }
        }
        return null;
    }

    
    private static boolean isProblematicClass(String className) {
        if (className == null) return false;
        
        
        if (className.contains("kotlinx.coroutines.test")) {
            return true;
        }
        
        
        if (className.contains("com.mediatek.perfservice") || 
            className.contains("com.mediatek.powerhalmgr")) {
            return true;
        }
        
        
        if (className.contains("androidx.datastore.preferences.protobuf") ||
            className.contains("NewInstanceSchemaFull") ||
            className.contains("ExtensionSchemaFull")) {
            return true;
        }
        
        
        if (className.contains("org.robolectric") ||
            className.contains("Robolectric")) {
            return true;
        }
        
        
        if (className.contains("TestMainDispatcherFactory") ||
            className.contains("PerfServiceWrapper") ||
            className.contains("PowerHalMgrFactory")) {
            return true;
        }
        
        return false;
    }

    
    public static void clearClassCache() {
        sClassCache.clear();
        Slog.d(TAG, "Class cache cleared");
    }

    
    public static String getCacheStats() {
        return "Class Cache: " + sClassCache.size() + " entries";
    }
}
