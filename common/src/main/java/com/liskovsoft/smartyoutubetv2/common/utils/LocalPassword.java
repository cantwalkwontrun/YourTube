package com.liskovsoft.smartyoutubetv2.common.utils;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Local PINs only. The fixed format allows pre-upgrade plaintext records to remain readable. */
public final class LocalPassword {
    private static final String PREFIX = "yt-pin-v1:";
    private static final String HEX = "0123456789abcdef";

    private LocalPassword() {}

    // Both release variants require API 21+. The pre-KitKat PRNG bug only
    // affects API 18 and older. Keep this helper usable in plain JVM tests.
    @android.annotation.SuppressLint("TrulyRandom")
    public static String encode(String input) {
        if (input == null) return null;
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return PREFIX + hex(salt) + hex(derive(input, salt));
    }

    public static boolean matches(String record, String input) {
        if (record == null) return true;
        if (input == null) return false;
        if (!isEncoded(record)) return record.equals(input);
        String payload = record.substring(PREFIX.length());
        byte[] salt = decode(payload.substring(0, 32));
        return MessageDigest.isEqual(decode(payload.substring(32)), derive(input, salt));
    }

    public static boolean isEncoded(String record) {
        return record != null && record.startsWith(PREFIX) && record.substring(PREFIX.length()).matches("[0-9a-f]{96}");
    }

    private static byte[] derive(String input, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(input.toCharArray(), salt, 120000, 256);
        try {
            // Supported on older Android TV releases as well as current devices.
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PIN verification unavailable", e);
        } finally {
            spec.clearPassword();
        }
    }

    public static String hex(byte[] value) {
        StringBuilder result = new StringBuilder(value.length * 2);
        for (byte b : value) result.append(HEX.charAt((b & 255) >>> 4)).append(HEX.charAt(b & 15));
        return result.toString();
    }

    private static byte[] decode(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++)
            result[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        return result;
    }
}
