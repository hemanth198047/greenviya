package com.greenviya.common;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class Audit {
    private final JdbcClient db;

    public Audit(JdbcClient db) { this.db = db; }

    public void log(UUID userId, String action, String detail) {
        db.sql("insert into audit_logs(user_id, action, detail) values (?,?,?)")
          .params(userId, action, detail).update();
    }
}
