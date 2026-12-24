package com.greenviya.auth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.greenviya.common.ApiException;
import org.junit.jupiter.api.Test;

class PasswordsTest {
    @Test
    void rejectsGuessableChoices() {
        assertThrows(ApiException.class, () -> Passwords.requireAcceptable("Password123", null));
        assertThrows(ApiException.class, () -> Passwords.requireAcceptable("aaaaaaaaaaaa", null));
        assertThrows(ApiException.class, () -> Passwords.requireAcceptable("me@example.com", "Me@Example.com"));
        assertDoesNotThrow(() -> Passwords.requireAcceptable("green-leaf-monsoon-42", "me@example.com"));
    }

    @Test
    void locksOneAccountAfterRepeatedFailuresOnly() {
        var throttle = new LoginThrottle();
        for (int i = 0; i < LoginThrottle.LIMIT; i++) throttle.failed("a@example.com");
        assertThrows(ApiException.class, () -> throttle.check("A@example.com"));
        assertDoesNotThrow(() -> throttle.check("b@example.com"));
    }
}
