package com.greenviya.iot;

import com.greenviya.auth.Tokens;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * Garden sensors. A device sends readings with its own key; it can do nothing else, and Greenviya never
 * sends commands to devices. Insights are simple statistics, not a trained model.
 */
@RestController
@RequestMapping("/api/v1")
public class IotController {
    public record Device(UUID id, String name, Double minSoilMoisture, OffsetDateTime lastSeenAt, Double soilMoisture,
            Double temperature, Double light, boolean simulated) {}
    record NewDevice(@NotBlank @Size(max = 60) String name,
            @DecimalMin("0") @DecimalMax("100") Double minSoilMoisture, boolean simulated) {}
    record Reading(@NotNull @Pattern(regexp = "SOIL_MOISTURE|TEMPERATURE|LIGHT") String metric,
            @NotNull @DecimalMin("-60") @DecimalMax("200000") Double value) {}
    record Point(double hour, double value) {}

    private final JdbcClient db;
    private final GardenAccess access;
    private final NotificationService notifications;

    public IotController(JdbcClient db, GardenAccess access, NotificationService notifications) {
        this.db = db;
        this.access = access;
        this.notifications = notifications;
    }

    private static String latest(String metric) {
        return "(select value from sensor_readings r where r.device_id = d.id and r.metric = '" + metric
                + "' order by recorded_at desc limit 1)";
    }

    @GetMapping("/gardens/{gardenId}/devices")
    List<Device> devices(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql("select d.id, d.name, d.min_soil_moisture, d.last_seen_at, " + latest("SOIL_MOISTURE")
                + " as soil_moisture, " + latest("TEMPERATURE") + " as temperature, " + latest("LIGHT")
                + " as light, d.simulated from iot_devices d where d.garden_id = ? order by d.name")
                .param(gardenId).query(Device.class).list();
    }

    /** The key is returned once and only its hash is stored. */
    @PostMapping("/gardens/{gardenId}/devices")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, String> add(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewDevice in) {
        access.require(Current.id(jwt), gardenId, Role.OWNER);
        String key = Tokens.random();
        db.sql("insert into iot_devices(garden_id, name, key_hash, min_soil_moisture, simulated) values (?,?,?,?,?)")
                .params(gardenId, in.name().trim(), Tokens.sha256(key), in.minSoilMoisture(), in.simulated()).update();
        return Map.of("key", key);
    }

    @DeleteMapping("/gardens/{gardenId}/devices/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.OWNER);
        db.sql("delete from iot_devices where id = ? and garden_id = ?").params(id, gardenId).update();
    }

    /** Device endpoint. More than one reading per metric per minute is ignored. */
    @PostMapping("/iot/readings")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void ingest(@RequestHeader(value = "X-Device-Key", required = false) String key, @Valid @RequestBody Reading in) {
        record Found(UUID id, UUID gardenId, String name, Double minSoilMoisture) {}
        Found d = key == null ? null : db.sql("select id, garden_id, name, min_soil_moisture from iot_devices where key_hash = ?")
                .param(Tokens.sha256(key)).query(Found.class).optional().orElse(null);
        if (d == null) throw ApiException.unauthorized("Unknown device");
        db.sql("update iot_devices set last_seen_at = now() where id = ?").param(d.id()).update();
        int stored = db.sql("insert into sensor_readings(device_id, metric, value) select :d, :m, :v where not exists("
                + "select 1 from sensor_readings where device_id = :d and metric = :m and recorded_at > now() - interval '1 minute')")
                .param("d", d.id()).param("m", in.metric()).param("v", in.value()).update();
        if (stored == 1) {
            record Hit(UUID id, String message) {}
            db.sql("select id, message from sensor_rules where device_id = :d and metric = :m and "
                    + "((comparison = 'ABOVE' and :v > threshold) or (comparison = 'BELOW' and :v < threshold))")
                    .param("d", d.id()).param("m", in.metric()).param("v", in.value()).query(Hit.class).list()
                    .forEach(hit -> db.sql("select user_id from garden_members where garden_id = ? and role in ('OWNER','EDITOR')")
                            .param(d.gardenId()).query(UUID.class).list()
                            .forEach(user -> notifications.add(user, "SENSOR", d.name(), hit.message(),
                                    "rule:" + hit.id() + ":" + LocalDate.now())));
        }
        if (stored == 1 && "SOIL_MOISTURE".equals(in.metric()) && d.minSoilMoisture() != null
                && in.value() < d.minSoilMoisture()) {
            db.sql("select user_id from garden_members where garden_id = ? and role in ('OWNER','EDITOR')")
                    .param(d.gardenId()).query(UUID.class).list()
                    .forEach(user -> notifications.add(user, "SENSOR", "Soil is dry",
                            d.name() + " reads " + Math.round(in.value()) + "% moisture. Check the soil before watering.",
                            "soil:" + d.id() + ":" + LocalDate.now()));
        }
    }

    public record Sample(OffsetDateTime at, String metric, double value) {}

    @GetMapping("/gardens/{gardenId}/devices/{id}/readings")
    List<Sample> readings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql("select r.recorded_at as at, r.metric, r.value from sensor_readings r join iot_devices d on d.id = r.device_id "
                + "where d.id = ? and d.garden_id = ? and r.recorded_at > now() - interval '7 days' order by r.recorded_at limit 2000")
                .params(id, gardenId).query(Sample.class).list();
    }

    /** Fills a device marked as simulated with a made-up day of drying soil, for trying the screens without hardware. */
    @PostMapping("/gardens/{gardenId}/devices/{id}/simulate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void simulate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.OWNER);
        if (db.sql("select count(*) from iot_devices where id = ? and garden_id = ? and simulated").params(id, gardenId)
                .query(Integer.class).single() == 0) throw ApiException.bad("Only a simulated sensor can be given made-up readings");
        db.sql("delete from sensor_readings where device_id = ?").param(id).update();
        db.sql("""
                insert into sensor_readings(device_id, metric, value, recorded_at)
                select ?, m.metric, case m.metric when 'SOIL_MOISTURE' then 70 - (24 - h) * 1.1 + random() * 2
                    when 'TEMPERATURE' then 24 + 6 * sin(h / 4.0) else greatest(0, 20000 * sin(h / 7.6)) end,
                  now() - (24 - h) * interval '1 hour'
                from generate_series(0, 24) h cross join (values ('SOIL_MOISTURE'),('TEMPERATURE'),('LIGHT')) m(metric)""")
                .param(id).update();
        db.sql("update iot_devices set last_seen_at = now() where id = ?").param(id).update();
    }

    /** Dry-out estimates from sensor trends, and how actual care compares with the schedule. */
    @GetMapping("/gardens/{gardenId}/insights")
    Map<String, List<String>> insights(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        var out = new ArrayList<String>();
        for (Device d : devices(jwt, gardenId)) {
            if (d.minSoilMoisture() == null) continue;
            List<Point> points = db.sql("select extract(epoch from recorded_at - now())::float8 / 3600 as hour, value "
                    + "from sensor_readings where device_id = ? and metric = 'SOIL_MOISTURE' "
                    + "and recorded_at > now() - interval '72 hours' order by recorded_at").param(d.id()).query(Point.class).list();
            Double hours = hoursUntil(points, d.minSoilMoisture());
            if (hours != null) out.add(d.name() + ": at the recent rate, soil reaches your limit in about " + Math.round(hours) + " hours.");
        }
        record Habit(String nickname, String eventType, double days, int times) {}
        db.sql("""
                select p.nickname, e.event_type, (extract(epoch from max(e.occurred_at) - min(e.occurred_at)) / 86400
                         / (count(*) - 1))::float8 as days, count(*)::int as times
                from care_events e join plants p on p.id = e.plant_id
                where p.garden_id = ? and p.status = 'ACTIVE' and e.occurred_at > now() - interval '90 days'
                group by p.id, p.nickname, e.event_type having count(*) >= 4 order by 1, 2 limit 30""")
                .param(gardenId).query(Habit.class).list().stream().filter(h -> h.days() >= 0.5)
                .forEach(h -> out.add("%s: %s about every %.1f days over the last %d records."
                        .formatted(h.nickname(), h.eventType().toLowerCase().replace('_', ' '), h.days(), h.times())));
        return Map.of("insights", out);
    }

    /** Least-squares line through the readings. Null unless the soil is clearly drying and still above the limit. */
    static Double hoursUntil(List<Point> p, double limit) {
        if (p.size() < 6 || p.getLast().hour() - p.getFirst().hour() < 3) return null;
        double mx = p.stream().mapToDouble(Point::hour).average().orElseThrow();
        double my = p.stream().mapToDouble(Point::value).average().orElseThrow();
        double sxy = 0, sxx = 0;
        for (Point q : p) {
            sxy += (q.hour() - mx) * (q.value() - my);
            sxx += (q.hour() - mx) * (q.hour() - mx);
        }
        double slope = sxy / sxx, now = p.getLast().value();
        if (slope > -0.05 || now <= limit) return null;
        double hours = (limit - now) / slope;
        return hours <= 168 ? hours : null;
    }
}
