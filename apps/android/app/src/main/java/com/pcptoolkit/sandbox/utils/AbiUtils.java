package com.pcptoolkit.sandbox.utils;

import java.io.File;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.pcptoolkit.sandbox.SandboxEngine;

public class ABIUtils {
    private boolean has64Bit;
    private boolean has32Bit;

    public static boolean isSupport(File apkFile) {
        // Installation checks once per incoming APK. Do not reuse stale ABI data
        // when an APK at the same path has been replaced.
        ABIUtils abiUtils = new ABIUtils(apkFile);
        if (abiUtils.isEmptyAib()) return true;
        if (SandboxEngine.is64Bit()) return abiUtils.is64Bit();
        return abiUtils.is32Bit();
    }

    public ABIUtils(File apkFile) {
        try (ZipFile zipFile = new ZipFile(apkFile)) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            while (entries.hasMoreElements()) {
                ZipEntry zipEntry = entries.nextElement();
                String name = zipEntry.getName();
                if (name.startsWith("lib/arm64-v8a/")) {
                    has64Bit = true;
                } else if (name.startsWith("lib/armeabi-v7a/") || name.startsWith("lib/armeabi/")) {
                    has32Bit = true;
                }
                if (has64Bit && has32Bit) break;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public boolean is64Bit() {
        return has64Bit;
    }

    public boolean is32Bit() {
        return has32Bit;
    }

    public boolean isEmptyAib() {
        return !has64Bit && !has32Bit;
    }
}
