package com.greenviya.common;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** People the administrator has named as qualified in a field. */
@Component
public class Experts {
    private final JdbcClient db;

    public Experts(JdbcClient db) { this.db = db; }

    public boolean is(UUID userId) {
        return db.sql("select coalesce(expert_field, '') <> '' from users where id = ?").param(userId)
                .query(Boolean.class).optional().orElse(false);
    }

    public void require(UUID userId) {
        if (!is(userId)) throw new ApiException(HttpStatus.FORBIDDEN, "Only listed experts can do this");
    }
}
