package org.telegram.messenger.mod;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * safegram password hashing, pure Java so it can be unit-tested on the JVM.
 * New hashes: "v2:" + PBKDF2-HMAC-SHA256 (60k rounds). Old builds stored one salted SHA-256;
 * those still match and the caller re-hashes them.
 */
public final class PasswordHash {

    static final int ITERATIONS = 60_000;
    private static final String V2 = "v2:";

    private PasswordHash() {
    }

    public static String hash(String password, byte[] salt) {
        return V2 + hex(pbkdf2(password, salt, ITERATIONS));
    }

    public static boolean isCurrent(String stored) {
        return stored.startsWith(V2);
    }

    /** True when password matches stored (either format). */
    public static boolean matches(String stored, String password, byte[] salt) {
        if (stored == null || password == null || password.isEmpty()) {
            return false;
        }
        String expected = isCurrent(stored) ? hash(password, salt) : legacy(password, salt);
        return MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * PBKDF2-HMAC-SHA256 (RFC 8018), one 32-byte block. Built on Mac because the
     * "PBKDF2WithHmacSHA256" key factory only exists from Android 8, and minSdk is 23.
     */
    static byte[] pbkdf2(String password, byte[] salt, int iterations) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(password.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(salt);
            byte[] u = mac.doFinal(new byte[]{0, 0, 0, 1});
            byte[] out = u.clone();
            for (int i = 1; i < iterations; i++) {
                u = mac.doFinal(u);
                for (int j = 0; j < out.length; j++) {
                    out[j] ^= u[j];
                }
            }
            return out;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Format of the first builds: SHA-256(salt + password + salt), upper-case hex. */
    static String legacy(String password, byte[] salt) {
        try {
            byte[] pass = password.getBytes(StandardCharsets.UTF_8);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt);
            md.update(pass);
            md.update(salt);
            return hex(md.digest());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String hex(byte[] bytes) {
        final char[] digits = "0123456789ABCDEF".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[i * 2] = digits[(bytes[i] >> 4) & 0xF];
            out[i * 2 + 1] = digits[bytes[i] & 0xF];
        }
        return new String(out);
    }

    static byte[] unhex(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        return out;
    }
}
