package com.greenviya.iot;

import com.greenviya.auth.Tokens;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/**
 * Alert rules, device health and manual commands. Rules only notify; nothing is switched on by a rule.
 * A command is a request a device may fetch. Greenviya cannot tell what the hardware then does.
 */
@RestController
@RequestMapping("/api/v1")
public class DeviceControlController {
    public record Rule(UUID id, String metric, String comparison, double threshold, String message) {}
    record NewRule(@NotNull @Pattern(regexp = "SOIL_MOISTURE|TEMPERATURE|LIGHT") String metric,
            @NotNull @Pattern(regexp = "ABOVE|BELOW") String comparison, @NotNull Double threshold,
            @NotBlank @Size(max = 200) String message) {}
    record Settings(boolean acceptsCommands, @Min(1) @Max(168) Integer quietAlertHours) {}
    record Run(@Min(1) @Max(300) int seconds) {}
    public record Command(UUID id, int seconds, OffsetDateTime createdAt, OffsetDateTime deliveredAt, OffsetDateTime doneAt) {}
    public record Health(boolean acceptsCommands, Integer quietAlertHours, OffsetDateTime lastSeenAt, boolean quiet,
            int readingsLastDay, List<Rule> rules, List<Command> commands) {}
    public record Pending(UUID id, int seconds) {}

    private final JdbcClient db;
    private final GardenAccess access;
    private final NotificationService notifications;

    private final int keepDays;

    public DeviceControlController(JdbcClient db, GardenAccess access, NotificationService notifications,
            @org.springframework.beans.factory.annotation.Value("${SENSOR_KEEP_DAYS:400}") int keepDays) {
        this.keepDays = keepDays;
        this.db = db;
        this.access = access;
        this.notifications = notifications;
    }

    private void device(Jwt jwt, UUID garden, UUID device, Role role) {
        access.require(Current.id(jwt), garden, role);
        if (!db.sql("select exists(select 1 from iot_devices where id = ? and garden_id = ?)").params(device, garden)
                .query(Boolean.class).single()) throw ApiException.notFound("Device");
    }

    @GetMapping("/gardens/{gardenId}/devices/{id}/control")
    Health health(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        device(jwt, gardenId, id, Role.VIEWER);
        List<Rule> rules = db.sql("select id, metric, comparison, threshold, message from sensor_rules where device_id = ? order by metric, threshold")
                .param(id).query(Rule.class).list();
        List<Command> commands = db.sql("select id, seconds, created_at, delivered_at, done_at from device_commands where device_id = ? order by created_at desc limit 5")
                .param(id).query(Command.class).list();
        record Row(boolean acceptsCommands, Integer quietAlertHours, OffsetDateTime lastSeenAt, boolean quiet, int readings) {}
        Row r = db.sql("select accepts_commands, quiet_alert_hours, last_seen_at, "
                + "coalesce(last_seen_at < now() - coalesce(quiet_alert_hours, 24) * interval '1 hour', true) as quiet, "
                + "(select count(*) from sensor_readings s where s.device_id = d.id and s.recorded_at > now() - interval '1 day')::int as readings "
                + "from iot_devices d where id = ?").param(id).query(Row.class).single();
        return new Health(r.acceptsCommands(), r.quietAlertHours(), r.lastSeenAt(), r.quiet(), r.readings(), rules, commands);
    }

    @PutMapping("/gardens/{gardenId}/devices/{id}/control")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void settings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id, @Valid @RequestBody Settings in) {
        device(jwt, gardenId, id, Role.OWNER);
        db.sql("update iot_devices set accepts_commands = ?, quiet_alert_hours = ? where id = ?")
                .params(in.acceptsCommands(), in.quietAlertHours(), id).update();
    }

    @PostMapping("/gardens/{gardenId}/devices/{id}/rules")
    @ResponseStatus(HttpStatus.CREATED)
    void rule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id, @Valid @RequestBody NewRule in) {
        device(jwt, gardenId, id, Role.OWNER);
        if (db.sql("select count(*) from sensor_rules where device_id = ?").param(id).query(Integer.class).single() >= 10) {
            throw ApiException.bad("Up to ten rules for a device");
        }
        db.sql("insert into sensor_rules(device_id, metric, comparison, threshold, message) values (?,?,?,?,?)")
                .params(id, in.metric(), in.comparison(), in.threshold(), in.message().trim()).update();
    }

    @DeleteMapping("/gardens/{gardenId}/devices/{id}/rules/{ruleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeRule(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id, @PathVariable UUID ruleId) {
        device(jwt, gardenId, id, Role.OWNER);
        db.sql("delete from sensor_rules where id = ? and device_id = ?").params(ruleId, id).update();
    }

    @PostMapping("/gardens/{gardenId}/devices/{id}/commands")
    @ResponseStatus(HttpStatus.CREATED)
    void command(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id, @Valid @RequestBody Run in) {
        device(jwt, gardenId, id, Role.OWNER);
        int added = db.sql("insert into device_commands(device_id, seconds, created_by) select d.id, ?, ? from iot_devices d "
                + "where d.id = ? and d.accepts_commands and not exists(select 1 from device_commands c where c.device_id = d.id "
                + "and c.created_at > now() - interval '10 minutes' and c.done_at is null)")
                .params(in.seconds(), Current.id(jwt), id).update();
        if (added == 0) throw ApiException.bad("Turn on commands for this device, or wait for the last one to finish or expire");
    }

    private UUID byKey(String key) {
        UUID id = key == null ? null : db.sql("select id from iot_devices where key_hash = ?").param(Tokens.sha256(key))
                .query(UUID.class).optional().orElse(null);
        if (id == null) throw ApiException.unauthorized("Unknown device");
        return id;
    }

    /** Device endpoint. Each command is handed out once, and only for ten minutes after it was asked for. */
    @GetMapping("/iot/commands")
    @Transactional
    List<Pending> pending(@RequestHeader(value = "X-Device-Key", required = false) String key) {
        return db.sql("update device_commands c set delivered_at = now() from iot_devices d where d.id = c.device_id "
                + "and d.id = ? and d.accepts_commands and c.delivered_at is null and c.created_at > now() - interval '10 minutes' "
                + "returning c.id, c.seconds").param(byKey(key)).query(Pending.class).list();
    }

    @PostMapping("/iot/commands/{id}/done")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void done(@RequestHeader(value = "X-Device-Key", required = false) String key, @PathVariable UUID id) {
        db.sql("update device_commands set done_at = now() where id = ? and device_id = ? and delivered_at is not null")
                .params(id, byKey(key)).update();
    }

    /** Tells owners once a day when a device they asked about has stopped reporting. */
    @Scheduled(cron = "0 35 * * * *")
    void quietDevices() {
        record Quiet(UUID id, UUID userId, String name) {}
        db.sql("select d.id, m.user_id, d.name from iot_devices d join garden_members m on m.garden_id = d.garden_id and m.role = 'OWNER' "
                + "where d.quiet_alert_hours is not null and d.last_seen_at < now() - d.quiet_alert_hours * interval '1 hour'")
                .query(Quiet.class).list()
                .forEach(q -> notifications.add(q.userId(), "SENSOR", "Sensor is quiet",
                        q.name() + " has not reported. Check its power and connection.", "quiet:" + q.id() + ":" + LocalDate.now()));
    }

    /** Old readings are removed; SENSOR_KEEP_DAYS=0 keeps everything. */
    @org.springframework.scheduling.annotation.Scheduled(cron = "0 50 3 * * *")
    void prune() {
        if (keepDays > 0) db.sql("delete from sensor_readings where recorded_at < now() - make_interval(days => ?)")
                .param(keepDays).update();
    }
}
