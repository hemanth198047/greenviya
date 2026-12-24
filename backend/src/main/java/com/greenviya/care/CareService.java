package com.greenviya.care;

import com.greenviya.common.ApiException;
import com.greenviya.common.UserClock;
import com.greenviya.garden.GardenAccess;
import com.greenviya.weather.Forecast;
import com.greenviya.weather.WeatherService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CareService {
    public record Schedule(UUID id, UUID plantId, String plantName, UUID gardenId, String gardenName,
            String careType, int baseIntervalDays, double adaptiveFactor, LocalDate nextDue, String reason,
            boolean enabled, Double containerLitres, String sunlight, String gardenType, Double latitude,
            Double longitude, String soilType, String growthStage) {}
    public record Due(UUID scheduleId, UUID plantId, String plantName, String gardenName, String careType,
            LocalDate dueOn, String reason, String advice) {}

    private static final String SELECT = """
            select s.id, s.plant_id, p.nickname as plant_name, g.id as garden_id, g.name as garden_name, s.care_type,
                   s.base_interval_days, s.adaptive_factor, s.next_due, s.reason, s.enabled, p.container_litres,
                   g.sunlight, g.garden_type, g.latitude, g.longitude, g.soil_type, p.growth_stage
            from care_schedules s join plants p on p.id = s.plant_id join gardens g on g.id = p.garden_id
            """;

    private final JdbcClient db;
    private final GardenAccess access;
    private final WeatherService weather;
    private final UserClock clock;

    public CareService(JdbcClient db, GardenAccess access, WeatherService weather, UserClock clock) {
        this.db = db;
        this.access = access;
        this.weather = weather;
        this.clock = clock;
    }

    /** Creates the default schedules for a new plant. */
    public void createDefaults(UUID userId, UUID plantId, UUID speciesId) {
        record Base(int waterIntervalDays, Integer fertilizeIntervalDays, Integer pruneIntervalDays) {}
        Base base = speciesId == null ? new Base(3, null, null) : db.sql(
                "select water_interval_days, fertilize_interval_days, prune_interval_days from species where id = ?")
                .param(speciesId).query(Base.class).optional().orElseThrow(() -> ApiException.bad("Unknown species"));
        LocalDate today = clock.today(userId);
        add(plantId, "WATER", base.waterIntervalDays(), today);
        add(plantId, "INSPECT", 7, today.plusDays(7));
        if (base.fertilizeIntervalDays() != null) {
            add(plantId, "FERTILIZE", base.fertilizeIntervalDays(), today.plusDays(base.fertilizeIntervalDays()));
        }
        if (base.pruneIntervalDays() != null) {
            add(plantId, "PRUNE", base.pruneIntervalDays(), today.plusDays(base.pruneIntervalDays()));
        }
    }

    public void add(UUID plantId, String careType, int days, LocalDate due) {
        db.sql("insert into care_schedules(plant_id, care_type, base_interval_days, next_due, reason) "
                + "values (?,?,?,?,?) on conflict (plant_id, care_type) do update set "
                + "base_interval_days = excluded.base_interval_days, next_due = excluded.next_due, enabled = true")
                .params(plantId, careType, days, due, "base " + days + " days").update();
    }

    public List<Schedule> forPlant(UUID plantId) {
        return db.sql(SELECT + " where s.plant_id = ? order by s.next_due").param(plantId).query(Schedule.class).list();
    }

    private List<Schedule> forUser(UUID userId) {
        return db.sql(SELECT + " join garden_members m on m.garden_id = g.id and m.user_id = ? "
                + "where s.enabled and p.status = 'ACTIVE' order by s.next_due")
                .param(userId).query(Schedule.class).list();
    }

    public List<Due> due(UUID userId, int days) {
        LocalDate today = clock.today(userId);
        LocalDate until = today.plusDays(days);
        List<Due> out = new ArrayList<>();
        for (Schedule s : forUser(userId)) {
            if (s.nextDue().isAfter(until)) continue;
            String advice = null;
            if ("WATER".equals(s.careType())) {
                advice = CareEngine.rainAdvice(outdoors(s), forecast(s), s.nextDue(), today);
            }
            out.add(new Due(s.id(), s.plantId(), s.plantName(), s.gardenName(), s.careType(), s.nextDue(),
                    s.reason(), advice));
        }
        return out;
    }

    /** Projects schedules forward for calendar views. Dates after the next one are estimates. */
    public List<Due> calendar(UUID userId, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || to.isAfter(from.plusDays(366))) throw ApiException.bad("Invalid date range");
        List<Due> out = new ArrayList<>();
        for (Schedule s : forUser(userId)) {
            int step = Math.max(1, (int) Math.round(s.baseIntervalDays() * s.adaptiveFactor()));
            for (LocalDate d = s.nextDue(); !d.isAfter(to); d = d.plusDays(step)) {
                if (!d.isBefore(from)) {
                    out.add(new Due(s.id(), s.plantId(), s.plantName(), s.gardenName(), s.careType(), d,
                            s.reason(), null));
                }
            }
        }
        out.sort(java.util.Comparator.comparing(Due::dueOn));
        return out;
    }

    /**
     * Records the care and schedules the next one. clientRef makes retries from offline queues safe.
     * soil is what the gardener observed before watering: DRY, OK or WET.
     */
    @Transactional
    public void complete(UUID userId, UUID scheduleId, String soil, String note, String clientRef) {
        Schedule s = db.sql(SELECT + " where s.id = ? for update of s").param(scheduleId).query(Schedule.class)
                .optional().orElseThrow(() -> ApiException.notFound("Schedule"));
        access.require(userId, s.gardenId(), GardenAccess.Role.EDITOR);
        int inserted = db.sql("insert into care_events(plant_id, user_id, event_type, note, client_ref) "
                + "values (?,?,?,?,?) on conflict (plant_id, client_ref) do nothing")
                .params(s.plantId(), userId, s.careType(), note, clientRef).update();
        if (inserted == 0) return;
        double factor = s.adaptiveFactor();
        if ("WATER".equals(s.careType())) {
            if ("WET".equals(soil)) factor *= 1.15;
            if ("DRY".equals(soil)) factor *= 0.85;
            factor = Math.min(2.0, Math.max(0.5, factor));
        }
        var result = CareEngine.interval(s.careType(), s.baseIntervalDays(), factor,
                new CareEngine.Conditions(s.containerLitres(), s.sunlight(), outdoors(s), forecast(s),
                        s.soilType(), s.growthStage()));
        db.sql("update care_schedules set adaptive_factor = ?, next_due = ?, reason = ? where id = ?")
                .params(factor, clock.today(userId).plusDays(result.days()), result.reason(), scheduleId).update();
    }

    public void snooze(UUID userId, UUID scheduleId, int days) {
        UUID plantId = db.sql("select plant_id from care_schedules where id = ?").param(scheduleId)
                .query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Schedule"));
        access.requirePlant(userId, plantId, GardenAccess.Role.EDITOR);
        db.sql("update care_schedules set next_due = ? where id = ?")
                .params(clock.today(userId).plusDays(days), scheduleId).update();
    }

    private static boolean outdoors(Schedule s) { return !"INDOOR".equals(s.gardenType()); }

    private Forecast forecast(Schedule s) { return weather.report(s.latitude(), s.longitude()).forecast(); }
}
