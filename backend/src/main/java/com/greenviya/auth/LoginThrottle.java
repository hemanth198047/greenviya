package com.greenviya.auth;

import com.greenviya.common.ApiException;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Slows password guessing against one account from many addresses. In memory, so per application instance.
 * The pause is temporary, and a password reset is unaffected.
 */
@Component
public class LoginThrottle {
    static final int LIMIT = 10;
    private static final long WINDOW_MILLIS = 15 * 60_000;
    private record Failures(long since, int count) {}
    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    void check(String email) {
        Failures f = failures.get(key(email));
        if (f != null && f.count() >= LIMIT && System.currentTimeMillis() - f.since() < WINDOW_MILLIS) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Try again in 15 minutes.");
        }
    }

    void failed(String email) {
        long now = System.currentTimeMillis();
        if (failures.size() > 10_000) failures.values().removeIf(f -> now - f.since() >= WINDOW_MILLIS);
        failures.merge(key(email), new Failures(now, 1),
                (old, one) -> now - old.since() < WINDOW_MILLIS ? new Failures(old.since(), old.count() + 1) : one);
    }

    void succeeded(String email) { failures.remove(key(email)); }

    private static String key(String email) { return email.trim().toLowerCase(Locale.ROOT); }
}
