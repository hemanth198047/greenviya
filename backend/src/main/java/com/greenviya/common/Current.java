package com.greenviya.common;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

public final class Current {
    private Current() {}

    public static UUID id(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
