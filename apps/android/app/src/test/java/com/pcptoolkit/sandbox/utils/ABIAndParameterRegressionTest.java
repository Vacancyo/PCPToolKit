package com.pcptoolkit.sandbox.utils;

import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.*;

public class ABIAndParameterRegressionTest {
    private void checkAbi(boolean arm32, boolean arm64, String... names) throws Exception {
        File apk = Files.createTempFile("pcp-abi", ".apk").toFile();
        try {
            try (ZipOutputStream output = new ZipOutputStream(new FileOutputStream(apk))) {
                for (String name : names) {
                    output.putNextEntry(new ZipEntry(name));
                    output.write(0);
                    output.closeEntry();
                }
            }
            ABIUtils abi = new ABIUtils(apk);
            assertEquals(arm32, abi.is32Bit());
            assertEquals(arm64, abi.is64Bit());
            assertEquals(!arm32 && !arm64, abi.isEmptyAib());
        } finally {
            Files.deleteIfExists(apk.toPath());
        }
    }

    @Test public void recognizedArmAbisAndExistingEmptyPolicy() throws Exception {
        checkAbi(true, false, "lib/armeabi-v7a/libgame.so");
        checkAbi(true, false, "lib/armeabi/libgame.so");
        checkAbi(false, true, "lib/arm64-v8a/libgame.so");
        checkAbi(true, true, "lib/arm64-v8a/libgame.so", "lib/armeabi-v7a/libgame.so", "assets/a");
        checkAbi(false, false, "assets/a", "lib/x86/libgame.so");
    }

    @Test public void firstParameterUsesExactClassAndNullSafeSearch() {
        Object[] args = {null, 7, "first", "second"};
        assertEquals("first", MethodParameterUtils.getFirstParam(args, String.class));
        assertEquals(Integer.valueOf(7), MethodParameterUtils.getFirstParam(args, Integer.class));
        assertNull(MethodParameterUtils.getFirstParam(args, Number.class));
        assertNull(MethodParameterUtils.getFirstParam(null, String.class));
        assertNull(MethodParameterUtils.getFirstParam(args, null));
    }
}
