package com.pcptoolkit.sandbox.utils;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Random;
import static org.junit.Assert.*;

public class HashAndThrottleRegressionTest {
    @Test public void byteHashMatchesPreviousHexFormatting() throws Exception {
        Random random = new Random(1602);
        for (int length : new int[] {0, 1, 16, 128, 4096}) {
            byte[] input = new byte[length];
            random.nextBytes(input);
            byte[] digest = MessageDigest.getInstance("MD5").digest(input);
            StringBuilder expected = new StringBuilder(32);
            for (byte value : digest) {
                expected.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            }
            assertEquals(expected.toString(), MD5Utils.md5Bytes(input));
        }
        assertNull(MD5Utils.md5Bytes(null));
    }

    @Test public void stringHashStillUsesUtf8() {
        String value = "PCP\u4e2d\u6587\ud83d\ude00";
        assertEquals(MD5Utils.md5Bytes(value.getBytes(StandardCharsets.UTF_8)), MD5Utils.md5(value));
        assertNull(MD5Utils.md5(null));
    }

    @Test public void thresholdAndResetAreUnchanged() {
        TransactionThrottler throttler = new TransactionThrottler();
        assertFalse(throttler.shouldThrottle());
        for (int i = 0; i < 49; i++) throttler.recordFailure();
        assertFalse(throttler.shouldThrottle());
        throttler.recordFailure();
        assertTrue(throttler.shouldThrottle());
        throttler.reset();
        assertFalse(throttler.shouldThrottle());
        for (int i = 0; i < 49; i++) throttler.recordFailure();
        assertFalse(throttler.shouldThrottle());
        throttler.recordFailure();
        assertTrue(throttler.shouldThrottle());
    }
}
