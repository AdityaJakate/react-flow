package com.eqomply.rbisimplify.digest;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A reader's email address, checked for shape and length only (RFC 5321 limits: 64 before the @, 320 in all). The
 * part after the @ is lower-cased; the part before it is kept as typed. Pure.
 */
public final class EmailAddress {
    private EmailAddress() {}

    static final int MAX_LENGTH = 320;
    static final int MAX_LOCAL = 64;
    private static final Pattern SHAPE = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");

    /**
     * @return the address to store
     * @throws IllegalArgumentException with the words a reader sees (a 400)
     */
    public static String normalise(String raw) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("Enter an email address such as name@example.com.");
        String a = raw.strip();
        if (a.length() > MAX_LENGTH) throw new IllegalArgumentException("An email address can be at most 320 characters.");
        int at = a.lastIndexOf('@');
        if (!SHAPE.matcher(a).matches() || at > MAX_LOCAL || a.startsWith(".") || a.contains("..") || a.charAt(at - 1) == '.')
            throw new IllegalArgumentException("Enter an email address such as name@example.com.");
        return a.substring(0, at + 1) + a.substring(at + 1).toLowerCase(Locale.ROOT);
    }
}
