package com.eqomply.rbisimplify.digest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** Link tokens: 32 random bytes as URL-safe base64 (43 characters), compared in constant time. */
public final class DigestTokens {
    private DigestTokens() {}

    static final int BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    public static String generate() {
        byte[] b = new byte[BYTES];
        RANDOM.nextBytes(b);
        return ENCODER.encodeToString(b);
    }

    /** True only when both are present and equal, taking the same time whatever the first differing character. */
    public static boolean matches(String stored, String given) {
        if (stored == null || given == null) return false;
        return MessageDigest.isEqual(stored.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }

    /** A token's shape, checked before any lookup: 43 URL-safe base64 characters. */
    public static boolean wellFormed(String token) {
        return token != null && token.matches("[A-Za-z0-9_-]{43}");
    }
}
