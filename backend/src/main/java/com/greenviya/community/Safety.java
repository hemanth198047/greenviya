package com.greenviya.community;

import com.greenviya.common.ApiException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Basic anti-spam rules shared by user-generated content. */
@Component
public class Safety {
    private static final Pattern LINK = Pattern.compile("(?i)(https?://|www\\.)");
    private final JdbcClient db;

    public Safety(JdbcClient db) { this.db = db; }

    /** table is a constant supplied by the calling code, never by a request. */
    public void check(UUID userId, String table, String authorColumn, int perHour, String text) {
        if (text != null && LINK.matcher(text).results().count() > 3) throw ApiException.bad("Too many links");
        long recent = db.sql("select count(*) from " + table + " where " + authorColumn
                + " = ? and created_at > now() - interval '1 hour'").param(userId).query(Long.class).single();
        if (recent >= perHour) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "You are posting too quickly. Try again later.");
        }
    }
}
