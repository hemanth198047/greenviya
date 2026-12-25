package com.greenviya.auth;

import com.greenviya.common.ApiException;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Slows password guessing against one account from many addresses. Kept in the database, so it survives a restart
 * and is shared by all instances. The pause is temporary, and a password reset is unaffected.
 */
@Component
public class LoginThrottle {
    static final int LIMIT = 10;
    private final JdbcClient db;

    public LoginThrottle(JdbcClient db) { this.db = db; }

    void check(String email) {
        if (db.sql("select exists(select 1 from login_failures where key = ? and count >= ? "
                + "and since > now() - interval '15 minutes')").params(key(email), LIMIT).query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Try again in 15 minutes.");
        }
    }

    /** Recorded even when the failed request rolls its own work back. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void failed(String email) {
        db.sql("delete from login_failures where since < now() - interval '1 day'").update();
        db.sql("insert into login_failures(key, since, count) values (?, now(), 1) on conflict (key) do update set "
                + "count = case when login_failures.since > now() - interval '15 minutes' then login_failures.count + 1 else 1 end, "
                + "since = case when login_failures.since > now() - interval '15 minutes' then login_failures.since else now() end")
                .param(key(email)).update();
    }

    void succeeded(String email) { db.sql("delete from login_failures where key = ?").param(key(email)).update(); }

    private static String key(String email) { return Tokens.sha256(email.trim().toLowerCase(Locale.ROOT)); }
}
