package com.greenviya.notification;

import com.greenviya.care.CareService;
import com.greenviya.common.UserClock;
import com.greenviya.weather.WeatherService;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** In-app notifications. Deduplication keys keep the volume to one per topic per day. */
@Service
public class NotificationService {
    public record Preferences(boolean plantCare, boolean weather, boolean activityReminders, int quietStart, int quietEnd, String emailDigest) {}
    private record Upcoming(UUID id, String title, OffsetDateTime startsAt, String meetingPoint) {}
    private record Location(Double latitude, Double longitude) {}

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final JdbcClient db;
    private final CareService care;
    private final WeatherService weather;
    private final UserClock clock;
    private final PushSender push;

    public NotificationService(JdbcClient db, CareService care, WeatherService weather, UserClock clock,
                               PushSender push) {
        this.push = push;
        this.db = db;
        this.care = care;
        this.weather = weather;
        this.clock = clock;
    }

    public Preferences preferences(UUID userId) {
        return db.sql("select plant_care, weather, activity_reminders, quiet_start, quiet_end, email_digest from notification_preferences where user_id = ?")
                .param(userId).query(Preferences.class).single();
    }

    public void generate(UUID userId) {
        Preferences prefs = preferences(userId);
        int hour = LocalTime.now(clock.zone(userId)).getHour();
        if (quiet(hour, prefs.quietStart(), prefs.quietEnd())) return;
        String today = clock.today(userId).toString();
        if (prefs.plantCare()) {
            int due = care.due(userId, 0).size();
            if (due > 0) {
                add(userId, "PLANT_CARE", "Plant care today", due + " care task(s) are due.", "care:" + today);
            }
        }
        if (prefs.activityReminders()) remindActivities(userId);
        if (prefs.weather()) {
            warnGardens(userId);
            db.sql("select latitude, longitude from profiles where user_id = ? and latitude is not null "
                    + "and longitude is not null").param(userId).query(Location.class).optional()
                    .ifPresent(l -> weather.report(l.latitude(), l.longitude()).alerts()
                            .forEach(a -> add(userId, "WEATHER", "Weather alert: " + a.type(),
                                    a.date() + ": " + a.message(), "weather:" + a.type() + ":" + a.date())));
        }
    }

    /** Warnings for outdoor gardens that have their own location. Indoor gardens are left out. */
    private void warnGardens(UUID userId) {
        record Place(UUID id, String name, Double latitude, Double longitude) {}
        db.sql("select g.id, g.name, g.latitude, g.longitude from gardens g join garden_members m on m.garden_id = g.id "
                + "where m.user_id = ? and g.garden_type <> 'INDOOR' and g.latitude is not null and g.longitude is not null")
                .param(userId).query(Place.class).list()
                .forEach(g -> weather.report(g.latitude(), g.longitude()).alerts()
                        .forEach(a -> add(userId, "WEATHER", "Weather alert for " + g.name(),
                                a.date() + ": " + a.message(), "weather:" + g.id() + ":" + a.type() + ":" + a.date())));
    }

    /** One reminder for each activity the person has a place on that starts within two days. */
    private void remindActivities(UUID userId) {
        var when = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH).withZone(clock.zone(userId));
        db.sql("select a.id, a.title, a.starts_at, a.meeting_point from signups s join activities a on a.id = s.activity_id "
                + "where s.user_id = ? and s.status = 'REGISTERED' and a.starts_at > now() "
                + "and a.starts_at <= now() + interval '48 hours'")
                .param(userId).query(Upcoming.class).list()
                .forEach(a -> add(userId, "ACTIVITY", "Volunteer activity coming up",
                        a.title() + " on " + when.format(a.startsAt())
                                + (a.meetingPoint() == null ? "" : ". Meet at: " + a.meetingPoint()),
                        "activity:" + a.id()));
    }

    static boolean quiet(int hour, int start, int end) {
        if (start == end) return false;
        return start < end ? hour >= start && hour < end : hour >= start || hour < end;
    }

    /** Adds a notice once per key and, when configured, pushes it outside quiet hours. */
    public void add(UUID userId, String category, String title, String body, String key) {
        int added = db.sql("insert into notifications(user_id, category, title, body, dedupe_key) values (?,?,?,?,?) "
                + "on conflict (user_id, dedupe_key) do nothing")
                .params(userId, category, title, body, key).update();
        if (added == 1) {
            Preferences prefs = preferences(userId);
            if (!quiet(LocalTime.now(clock.zone(userId)).getHour(), prefs.quietStart(), prefs.quietEnd())) {
                push.send(userId, title, body);
            }
        }
    }

    @Scheduled(cron = "0 5 * * * *")
    void hourly() {
        for (UUID id : db.sql("select id from users").query(UUID.class).list()) {
            try {
                generate(id);
            } catch (RuntimeException e) {
                log.warn("Notification generation failed for a user: {}", e.getClass().getSimpleName());
            }
        }
    }
}
