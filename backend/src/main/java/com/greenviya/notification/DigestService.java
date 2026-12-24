package com.greenviya.notification;

import com.greenviya.common.AppProperties;
import com.greenviya.common.UserClock;
import com.greenviya.mail.Mailer;
import java.time.LocalTime;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Daily or weekly email summaries of unread notices, around 8 a.m., only to confirmed addresses. */
@Service
public class DigestService {
    private record Due(UUID id, String email, String frequency) {}

    private final JdbcClient db;
    private final Mailer mailer;
    private final UserClock clock;
    private final String webUrl;

    public DigestService(JdbcClient db, Mailer mailer, UserClock clock, AppProperties props) {
        this.db = db;
        this.mailer = mailer;
        this.clock = clock;
        this.webUrl = props.email().webUrl();
    }

    @Scheduled(cron = "0 20 * * * *")
    void send() {
        if (!mailer.configured()) return;
        db.sql("select u.id, u.email, n.email_digest as frequency from users u join notification_preferences n on n.user_id = u.id "
                + "where n.email_digest <> 'NONE' and u.email_verified_at is not null and u.suspended_at is null")
                .query(Due.class).list().forEach(this::sendOne);
    }

    private void sendOne(Due d) {
        if (LocalTime.now(clock.zone(d.id())).getHour() != 8) return;
        var today = clock.today(d.id());
        int gap = "WEEKLY".equals(d.frequency()) ? 7 : 1;
        if (db.sql("update notification_preferences set last_digest_on = ? where user_id = ? "
                + "and (last_digest_on is null or last_digest_on <= ?)").params(today, d.id(), today.minusDays(gap)).update() == 0) return;
        var lines = db.sql("select '- ' || title || ': ' || body from notifications where user_id = ? and read_at is null "
                + "and created_at > now() - ? * interval '1 day' order by created_at desc limit 30")
                .params(d.id(), gap).query(String.class).list();
        if (lines.isEmpty()) return;
        mailer.send(d.email(), "Your Greenviya summary", String.join("\n", lines)
                + "\n\nOpen " + webUrl + "\nTurn these emails off under Alerts, Preferences.\n");
    }
}
