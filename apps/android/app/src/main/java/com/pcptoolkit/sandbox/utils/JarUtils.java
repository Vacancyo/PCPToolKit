package com.pcptoolkit.sandbox.utils;

import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;


public class JarUtils {
    private static final String TAG = "JarUtils";
    
    
    public static void copyFileWithProgress(InputStream input, File target, String fileName) throws IOException {
        if (input == null) {
            throw new IOException("Input stream is null");
        }
        
        if (target == null) {
            throw new IOException("Target file is null");
        }
        
        
        File targetDir = target.getParentFile();
        if (targetDir != null && !targetDir.exists() && !targetDir.mkdirs()) {
            throw new IOException("Failed to create target directory: " + targetDir);
        }
        
        File tempFile = null;
        
        try {
            
            tempFile = File.createTempFile(target.getName(), ".tmp", targetDir);
            
            long totalBytes = 0;
            try (FileOutputStream output = new FileOutputStream(tempFile)) {
            
                byte[] buffer = new byte[8192];
                int bytesRead;
                long lastLogTime = System.currentTimeMillis();
            
                while ((bytesRead = input.read(buffer)) != -1) {
                    output.write(buffer, 0, bytesRead);
                    totalBytes += bytesRead;
                
                
                    if (totalBytes % 102400 == 0 && System.currentTimeMillis() - lastLogTime > 1000) {
                        Log.d(TAG, "Copying " + fileName + ": " + (totalBytes / 1024) + "KB");
                        lastLogTime = System.currentTimeMillis();
                    }
                }
            
                output.flush();
            }
            
            
            if (!tempFile.renameTo(target)) {
                // Windows File.renameTo cannot replace an existing destination.
                // Only use an atomic replacement: never delete the previous target
                // before committing the complete temporary file.
                try {
                    Class.forName("java.nio.file.Files");
                    AtomicFileMove.replace(tempFile, target);
                } catch (ClassNotFoundException | LinkageError unavailable) {
                    // java.nio.file is not available on Android API 24/25;
                    // retain the previous failure behavior if native rename failed.
                    throw new IOException("Failed to move temporary file to target: " + target, unavailable);
                }
            }
            
            Log.d(TAG, "Successfully copied " + fileName + " (" + totalBytes + " bytes)");
            
        } catch (IOException e) {
            
            if (tempFile != null && tempFile.exists()) {
                if (!tempFile.delete()) {
                    Log.w(TAG, "Failed to delete temporary file: " + tempFile);
                }
            }
            throw e;
        }
    }
    
    
    // Isolate API 26+ NIO references from older Android class verification.
    private static final class AtomicFileMove {
        static void replace(File source, File target) throws IOException {
            java.nio.file.Files.move(source.toPath(), target.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static String calculateFileHash(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileInputStream fis = new FileInputStream(file)) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = fis.read(buffer)) != -1) {
                    digest.update(buffer, 0, bytesRead);
                }
            }
            
            byte[] hash = digest.digest();
            StringBuilder hexString = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hexString.append(Character.forDigit((b >>> 4) & 0xf, 16));
                hexString.append(Character.forDigit(b & 0xf, 16));
            }
            return hexString.toString();
            
        } catch (NoSuchAlgorithmException | IOException e) {
            Log.w(TAG, "Failed to calculate file hash", e);
            return null;
        }
    }

    public static int getOptimalBufferSize() {
        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory();
        
        if (maxMemory > 512 * 1024 * 1024) { 
            return 32768; 
        } else if (maxMemory > 256 * 1024 * 1024) { 
            return 16384; 
        } else {
            return 8192; 
        }
    }
}
