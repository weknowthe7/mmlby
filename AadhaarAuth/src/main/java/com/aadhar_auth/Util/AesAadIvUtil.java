package com.aadhar_auth.Util;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class AesAadIvUtil {
    // keep sizes in bits consistent with original usage
    public static final int IV_SIZE_BITS = 128;
    public static final int AAD_SIZE_BITS = 128;
    public static final int AUTH_TAG_SIZE_BITS = 128;

    private AesAadIvUtil() {
    }

    public static byte[] generateIv(String ts) {
        return getLastBits(ts, IV_SIZE_BITS / 8);
    }

    public static byte[] getLastBits(String str, int sizeBytes) {
        byte[] bytes = str.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == sizeBytes) {
            return bytes;
        }
        if (bytes.length > sizeBytes) {
            return Arrays.copyOfRange(bytes, bytes.length - sizeBytes, bytes.length);
        }
        // pad with zeros on the left to reach required length
        byte[] out = new byte[sizeBytes];
        System.arraycopy(bytes, 0, out, sizeBytes - bytes.length, bytes.length);
        return out;
    }

    public static byte[] generateAad(String ts) {
        return getLastBits(ts, AAD_SIZE_BITS / 8);
    }
}
