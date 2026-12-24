package com.greenviya.auth;

import com.greenviya.common.ApiException;
import java.util.Locale;
import java.util.Set;

/** Rejects the choices attackers try first. Length is checked by request validation. */
public final class Passwords {
    private static final Set<String> COMMON = Set.of("password123", "password1234", "1234567890", "12345678910",
            "qwertyuiop", "qwerty12345", "iloveyou123", "1q2w3e4r5t", "welcome123", "letmein123", "greenviya123",
            "india@12345", "password@123", "admin@12345", "abcdefghij", "1111111111", "0000000000");

    private Passwords() {}

    public static void requireAcceptable(String password, String email) {
        AuthService.requireBcryptSafe(password);
        String p = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(p) || p.chars().distinct().count() < 4
                || (email != null && p.equals(email.trim().toLowerCase(Locale.ROOT)))) {
            throw ApiException.bad("That password is too easy to guess");
        }
    }
}
