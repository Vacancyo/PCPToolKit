package com.pcptoolkit.sandbox.utils;

import java.io.File;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.pcptoolkit.sandbox.SandboxEngine;


public class AbiUtils {
    private final Set<String> mLibs = new HashSet<>();

    public static boolean isSupport(File apkFile) {
        // Installation checks once per incoming APK. Do not reuse stale ABI data
        // when an APK at the same path has been replaced.
        AbiUtils abiUtils = new AbiUtils(apkFile);
        if (abiUtils.isEmptyAib()) {
            return true;
        }

        if (SandboxEngine.is64Bit()) {
            return abiUtils.is64Bit();
        } else {
            return abiUtils.is32Bit();
        }
    }

    public AbiUtils(File apkFile) {
        try (ZipFile zipFile = new ZipFile(apkFile)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry zipEntry = entries.nextElement();
                String name = zipEntry.getName();
                if (name.startsWith("lib/arm64-v8a/")) {
                    mLibs.add("arm64-v8a");
                } else if (name.startsWith("lib/armeabi-v7a/")) {
                    mLibs.add("armeabi-v7a");
                } else if (name.startsWith("lib/armeabi/")) {
                    mLibs.add("armeabi");
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public boolean is64Bit() {
        return mLibs.contains("arm64-v8a");
    }

    public boolean is32Bit() {
        return mLibs.contains("armeabi") || mLibs.contains("armeabi-v7a");
    }

    public boolean isEmptyAib() {
        return mLibs.isEmpty();
    }
}
