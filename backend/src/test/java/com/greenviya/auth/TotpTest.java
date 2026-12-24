package com.greenviya.auth;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TotpTest {
    private static final byte[] RFC_KEY = "12345678901234567890".getBytes();

    /** Values from RFC 6238 appendix B, cut to six digits. */
    @Test
    void matchesThePublishedVectors() {
        assertEquals("287082", Totp.code(RFC_KEY, 59 / 30));
        assertEquals("081804", Totp.code(RFC_KEY, 1111111109L / 30));
        assertEquals("005924", Totp.code(RFC_KEY, 1234567890L / 30));
        assertArrayEquals(RFC_KEY, Totp.decode(Totp.base32(RFC_KEY)));
    }

    @Test
    void allowsOneStepOfClockDifferenceOnly() {
        String secret = Totp.base32(RFC_KEY);
        assertNotNull(Totp.matching(secret, "287082", 59 + 30));
        assertNull(Totp.matching(secret, "287082", 59 + 90));
    }
}
