package com.greenviya.notification;

import com.greenviya.care.CareService;
import com.greenviya.common.UserClock;
import com.greenviya.weather.WeatherService;
import java.time.LocalTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** In-app notifications. Deduplication keys keep the volume to one per topic per day. */
@Service
public class NotificationService {
    public record Preferences(boolean plantCare, boolean weather, int quietStart, int quietEnd) {}
    private record Location(Double latitude, Double longitude) {}

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final JdbcClient db;
    private final CareService care;
    private final WeatherService weather;
    private final UserClock clock;

    public NotificationService(JdbcClient db, CareService care, WeatherService weather, UserClock clock) {
        this.db = db;
        this.care = care;
        this.weather = weather;
        this.clock = clock;
    }

    public Preferences preferences(UUID userId) {
        return db.sql("select plant_care, weather, quiet_start, quiet_end from notification_preferences where user_id = ?")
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
        if (prefs.weather()) {
            db.sql("select latitude, longitude from profiles where user_id = ? and latitude is not null "
                    + "and longitude is not null").param(userId).query(Location.class).optional()
                    .ifPresent(l -> weather.report(l.latitude(), l.longitude()).alerts()
                            .forEach(a -> add(userId, "WEATHER", "Weather alert: " + a.type(),
                                    a.date() + ": " + a.message(), "weather:" + a.type() + ":" + a.date())));
        }
    }

    static boolean quiet(int hour, int start, int end) {
        if (start == end) return false;
        return start < end ? hour >= start && hour < end : hour >= start || hour < end;
    }

    private void add(UUID userId, String category, String title, String body, String key) {
        db.sql("insert into notifications(user_id, category, title, body, dedupe_key) values (?,?,?,?,?) "
                + "on conflict (user_id, dedupe_key) do nothing")
                .params(userId, category, title, body, key).update();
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
