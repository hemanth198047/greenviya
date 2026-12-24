package com.greenviya.auth;

import com.greenviya.common.AppProperties;
import com.greenviya.mail.Mailer;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Single-use links for verifying an address and resetting a password. Only token hashes are stored. */
@Component
public class AccountEmails {
    private final JdbcClient db;
    private final Mailer mailer;
    private final AppProperties props;

    public AccountEmails(JdbcClient db, Mailer mailer, AppProperties props) {
        this.db = db;
        this.mailer = mailer;
        this.props = props;
    }

    public boolean configured() { return mailer.configured(); }

    public void sendVerification(UUID userId) {
        send(userId, "VERIFY", 24 * 60, "Confirm your email address", "verify",
                "Open this link to confirm your email address. It works once, for 24 hours.");
    }

    public void sendReset(UUID userId) {
        send(userId, "RESET", 60, "Reset your password", "reset",
                "Open this link to choose a new password. It works once, for one hour. If you did not ask, ignore this.");
    }

    /** At most one message of a kind per account per minute. */
    private void send(UUID userId, String purpose, int minutes, String subject, String page, String intro) {
        if (!mailer.configured()) return;
        boolean recent = db.sql("select exists(select 1 from email_tokens where user_id = ? and purpose = ? "
                + "and created_at > now() - interval '1 minute')").params(userId, purpose).query(Boolean.class).single();
        if (recent) return;
        String to = db.sql("select email from users where id = ?").param(userId).query(String.class).single();
        String token = Tokens.random();
        db.sql("delete from email_tokens where user_id = ? and purpose = ?").params(userId, purpose).update();
        db.sql("insert into email_tokens(token_hash, user_id, purpose, expires_at) values (?,?,?, now() + ? * interval '1 minute')")
                .params(Tokens.sha256(token), userId, purpose, minutes).update();
        // The token sits after '#', so it is not sent to servers or written to access logs.
        mailer.send(to, props.productName() + ": " + subject,
                intro + "\n\n" + props.email().webUrl() + "/" + page + "#token=" + token + "\n");
    }
}
