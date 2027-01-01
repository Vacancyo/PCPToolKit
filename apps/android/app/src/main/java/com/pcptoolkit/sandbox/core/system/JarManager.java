package com.pcptoolkit.sandbox.core.system;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.JarUtils;


public class JarManager {
    private static final String TAG = "JarManager";
    
    
    private static final JarConfig.JarDefinition[] REQUIRED_JARS = JarConfig.getRequiredJars();
    private static final int BUFFER_SIZE = JarUtils.getOptimalBufferSize();
    private static final long MAX_RETRY_DELAY = JarConfig.MAX_RETRY_DELAY_MS;
    
    
    private final ConcurrentHashMap<String, File> jarCache = new ConcurrentHashMap<>();
    private final AtomicBoolean isInitialized = new AtomicBoolean(false);
    private final AtomicBoolean isInitializing = new AtomicBoolean(false);
    
    private static volatile JarManager instance;
    
    public static JarManager getInstance() {
        if (instance == null) {
            synchronized (JarManager.class) {
                if (instance == null) {
                    instance = new JarManager();
                }
            }
        }
        return instance;
    }
    
    private JarManager() {}
    
    
    public void initializeAsync() {
        if (isInitialized.get() || isInitializing.getAndSet(true)) {
            return;
        }
        
        new Thread(() -> {
            try {
                initializeJarEnvironment();
                isInitialized.set(true);
                Log.i(TAG, "JAR environment initialized successfully");
            } catch (Exception e) {
                Log.e(TAG, "Failed to initialize JAR environment", e);
            } finally {
                isInitializing.set(false);
            }
        }, "JarManager-Init").start();
    }
    
    
    public void initializeSync() {
        if (isInitialized.get()) {
            return;
        }
        
        try {
            initializeJarEnvironment();
            isInitialized.set(true);
            Log.i(TAG, "JAR environment initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize JAR environment", e);
            throw new RuntimeException("JAR environment initialization failed", e);
        }
    }
    
    
    public boolean isReady() {
        return isInitialized.get();
    }
    
    
    public File getJarFile(String jarName) {
        if (!isInitialized.get()) {
            Log.w(TAG, "JAR environment not initialized, attempting sync initialization");
            initializeSync();
        }
        
        File jarFile = jarCache.get(jarName);
        if (jarFile != null && jarFile.exists()) {
            return jarFile;
        }
        
        Log.w(TAG, "JAR file not found in cache: " + jarName);
        return null;
    }
    
    
    public File getEmptyJar() {
        return getJarFile("empty.jar");
    }
    
    
    
    
    private void initializeJarEnvironment() {
        Context context = SandboxEngine.getContext();
        if (context == null) {
            throw new IllegalStateException("SandboxEngine context is null");
        }
        
        Log.d(TAG, "Starting JAR environment initialization");
        
        for (JarConfig.JarDefinition jarDef : REQUIRED_JARS) {
            try {
                processJarFile(context, jarDef);
            } catch (Exception e) {
                Log.e(TAG, "Failed to process JAR file: " + jarDef.getAssetName(), e);
                
            }
        }
        
        
        verifyJarEnvironment();
    }
    
    
    private void processJarFile(Context context, JarConfig.JarDefinition jarDef) throws IOException {
        String jarName = jarDef.getAssetName();
        Log.d(TAG, "Processing JAR file: " + jarName + " (" + jarDef.getDescription() + ")");

        
        
        File targetFile = getTargetFile(jarDef);
        if (targetFile == null) {
            throw new IOException("Invalid JAR definition: " + jarName);
        }
        
        
        if (targetFile.exists() && isFileValid(targetFile, jarDef)) {
            Log.d(TAG, "JAR file already exists and is valid: " + jarName);
            jarCache.put(jarName, targetFile);
            return;
        }
        
        
        copyJarFromAssets(context, jarDef, targetFile);
        
        
        if (!isFileValid(targetFile, jarDef)) {
            throw new IOException("JAR file verification failed: " + jarName);
        }
        
        jarCache.put(jarName, targetFile);
        Log.d(TAG, "Successfully processed JAR file: " + jarName);
    }
    
    
    private File getTargetFile(JarConfig.JarDefinition jarDef) {
        return new File(SandboxEnvironment.getCacheDir(), jarDef.getFileName());
    }
    
    
    private void copyJarFromAssets(Context context, JarConfig.JarDefinition jarDef, File targetFile) throws IOException {
        String jarName = jarDef.getAssetName();
        InputStream inputStream = null;
        try {
            
            inputStream = context.getAssets().open(jarName);
            if (inputStream == null) {
                throw new IOException("Asset not found: " + jarName);
            }
            
            
            File targetDir = targetFile.getParentFile();
            if (!targetDir.exists() && !targetDir.mkdirs()) {
                throw new IOException("Failed to create target directory: " + targetDir);
            }
            
            
            JarUtils.copyFileWithProgress(inputStream, targetFile, jarName);
            
        } finally {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    Log.w(TAG, "Failed to close input stream for: " + jarName, e);
                }
            }
        }
    }
    

    
    
    private boolean isFileValid(File file, JarConfig.JarDefinition jarDef) {
        if (!file.exists()) {
            Log.w(TAG, "File does not exist: " + file);
            return false;
        }
        
        if (file.length() == 0) {
            Log.w(TAG, "File is empty: " + file);
            return false;
        }
        
        
        if (!JarConfig.validateFile(file, jarDef)) {
            Log.w(TAG, "File validation failed for " + jarDef.getAssetName() + 
                      " (size: " + file.length() + ", min: " + jarDef.getMinSize() + ")");
            return false;
        }
        
        

        
        return true;
    }
    

    
    
    private void verifyJarEnvironment() {
        boolean allValid = true;
        
        for (JarConfig.JarDefinition jarDef : REQUIRED_JARS) {
            String jarName = jarDef.getAssetName();
            File jarFile = jarCache.get(jarName);
            if (jarFile == null || !jarFile.exists()) {
                if (jarDef.isRequired()) {
                    Log.e(TAG, "Required JAR file missing: " + jarName);
                    allValid = false;
                } else {
                    Log.w(TAG, "Optional JAR file missing: " + jarName);
                }
            }
        }
        
        if (!allValid) {
            Log.w(TAG, "JAR environment verification failed - some required files are missing");
        } else {
            Log.i(TAG, "JAR environment verification passed");
        }
    }
    
    
    public void clearCache() {
        jarCache.clear();
        Log.d(TAG, "JAR cache cleared");
    }
    
    
}
