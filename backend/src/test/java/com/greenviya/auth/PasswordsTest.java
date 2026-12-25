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
}
