package com.pcptoolkit.sandbox.utils;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import com.pcptoolkit.sandbox.SandboxEngine;

import java.lang.reflect.Method;


public class ContextWrapperHook {
    private static final String TAG = "ContextWrapperHook";
    
    
    private static boolean initialized;

    public static synchronized void installHook() {
        if (initialized) return;
        try {
            Slog.d(TAG, "Installing ContextWrapper hook...");
            
            
            hookContextWrapperGetResources();
            
            initialized = true;
        } catch (Exception e) {
            Slog.e(TAG, "Failed to install ContextWrapper hook: " + e.getMessage(), e);
        }
    }
    
    
    private static void hookContextWrapperGetResources() {
        try {
            
            Class<?> contextWrapperClass = ContextWrapper.class;
            
            
            Method getResourcesMethod = contextWrapperClass.getDeclaredMethod("getResources");
            
            
            getResourcesMethod.setAccessible(true);
            
            
            Method customGetResources = ContextWrapperHook.class.getDeclaredMethod("safeGetResources", ContextWrapper.class);
            customGetResources.setAccessible(true);
            
            Slog.d(TAG, "ContextWrapper resource methods resolved");
            
        } catch (Exception e) {
            Slog.w(TAG, "Could not hook ContextWrapper.getResources(): " + e.getMessage());
        }
    }
    
    
    public static Resources safeGetResources(ContextWrapper contextWrapper) {
        try {
            
            Context baseContext = contextWrapper.getBaseContext();
            if (baseContext != null) {
                return baseContext.getResources();
            }
        } catch (Exception e) {
            Slog.w(TAG, "Error getting resources from base context: " + e.getMessage());
        }
        
        
        try {
            Context hostContext = SandboxEngine.getContext();
            if (hostContext != null) {
                return hostContext.getResources();
            }
        } catch (Exception e) {
            Slog.w(TAG, "Error getting host context resources: " + e.getMessage());
        }
        
        
        Slog.w(TAG, "All resource fallbacks failed, returning null");
        return null;
    }
    
    
}
