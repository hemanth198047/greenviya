package com.greenviya.common;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** "Today" differs by user time zone; all due dates are evaluated in it. */
@Component
public class UserClock {
    private final JdbcClient db;

    public UserClock(JdbcClient db) { this.db = db; }

    public ZoneId zone(UUID userId) {
        String zone = db.sql("select time_zone from profiles where user_id = ?").param(userId)
                .query(String.class).optional().orElse("UTC");
        try {
            return ZoneId.of(zone);
        } catch (DateTimeException e) {
            return ZoneId.of("UTC");
        }
    }

    public LocalDate today(UUID userId) { return LocalDate.now(zone(userId)); }
}
