package com.pcptoolkit.sandbox.utils;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

public class MD5Utils {
    private static final char[] HEX_DIGITS = { '0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f' };

    public static String md5(String input) {
        return input == null ? null : md5Bytes(input.getBytes(StandardCharsets.UTF_8));
    }

    static String md5Bytes(byte[] input) {
        if (input == null) return null;
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("MD5");
            byte[] resultByteArray = messageDigest.digest(input);
            return byteArrayToHex(resultByteArray);
        } catch (Exception e) { return null; }
    }

    private static String byteArrayToHex(byte[] byteArray) {
        char[] resultCharArray = new char[byteArray.length << 1];
        int index = 0;
        for (byte b : byteArray) {
            resultCharArray[index++] = HEX_DIGITS[b >>> 4 & 0xf];
            resultCharArray[index++] = HEX_DIGITS[b & 0xf];
        }
        return new String(resultCharArray);
    }

}
