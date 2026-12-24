package com.greenviya.notification;

import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    public record Item(UUID id, String category, String title, String body, OffsetDateTime readAt,
            OffsetDateTime createdAt) {}
    record Prefs(boolean plantCare, boolean weather, Boolean activityReminders, @Min(0) @Max(23) int quietStart, @Min(0) @Max(23) int quietEnd,
            @jakarta.validation.constraints.Pattern(regexp = "NONE|DAILY|WEEKLY") String emailDigest, Boolean projectTasks, Boolean learning, Boolean orders, Boolean appointments) {}

    private final JdbcClient db;
    private final NotificationService service;

    public NotificationController(JdbcClient db, NotificationService service) {
        this.db = db;
        this.service = service;
    }

    @GetMapping
    List<Item> list(@AuthenticationPrincipal Jwt jwt) {
        service.generate(Current.id(jwt));
        return db.sql("select id, category, title, body, read_at, created_at from notifications "
                + "where user_id = ? order by created_at desc limit 50")
                .param(Current.id(jwt)).query(Item.class).list();
    }

    @PostMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void readAll(@AuthenticationPrincipal Jwt jwt) {
        db.sql("update notifications set read_at = now() where user_id = ? and read_at is null")
                .param(Current.id(jwt)).update();
    }

    @GetMapping("/preferences")
    NotificationService.Preferences preferences(@AuthenticationPrincipal Jwt jwt) {
        return service.preferences(Current.id(jwt));
    }

    @PutMapping("/preferences")
    NotificationService.Preferences update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Prefs p) {
        db.sql("update notification_preferences set plant_care=?, weather=?, activity_reminders=coalesce(?, activity_reminders), quiet_start=?, quiet_end=?, email_digest=coalesce(?, email_digest), project_tasks=coalesce(?, project_tasks), learning=coalesce(?, learning), orders=coalesce(?, orders), appointments=coalesce(?, appointments) where user_id=?")
                .params(p.plantCare(), p.weather(), p.activityReminders(), p.quietStart(), p.quietEnd(), p.emailDigest(), p.projectTasks(), p.learning(), p.orders(), p.appointments(), Current.id(jwt)).update();
        return preferences(jwt);
    }
}
