package com.greenviya.garden;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.common.UserClock;
import com.greenviya.garden.GardenAccess.Role;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import com.greenviya.weather.Forecast;
import com.greenviya.weather.WeatherService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Sunlight zones, equipment, garden photos, health score, weather and planting windows. */
@RestController
@RequestMapping("/api/v1")
public class GardenExtrasController {
    record NewZone(@NotBlank @Size(max = 80) String name, @NotNull @Pattern(regexp = "LOW|PARTIAL|FULL") String sunlight,
            @Min(0) @DecimalMax("16") Double sunHours, @Size(max = 300) String note) {}
    record NewEquipment(@NotBlank @Size(max = 100) String name, @Min(1) int quantity, @Size(max = 300) String note) {}
    record Stage(@Pattern(regexp = "SEEDLING|YOUNG|MATURE|DORMANT") String stage) {}
    public record Zone(UUID id, String name, String sunlight, Double sunHours, String note) {}
    public record Equipment(UUID id, String name, int quantity, String note) {}
    public record Photo(UUID id, String caption, LocalDate takenOn) {}
    public record Factor(String label, int points) {}
    public record Score(Integer score, List<Factor> factors) {}
    public record Window(UUID speciesId, String commonName, String note) {}
    public record Windows(String basis, List<Window> species) {}

    private final JdbcClient db;
    private final GardenAccess access;
    private final FileStorage storage;
    private final WeatherService weather;
    private final UserClock clock;

    public GardenExtrasController(JdbcClient db, GardenAccess access, FileStorage storage, WeatherService weather,
            UserClock clock) {
        this.db = db;
        this.access = access;
        this.storage = storage;
        this.weather = weather;
        this.clock = clock;
    }

    @GetMapping("/gardens/{gardenId}/zones")
    List<Zone> zones(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql("select id, name, sunlight, sun_hours, note from garden_zones where garden_id = ? order by name")
                .param(gardenId).query(Zone.class).list();
    }

    @PostMapping("/gardens/{gardenId}/zones")
    @ResponseStatus(HttpStatus.CREATED)
    void addZone(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewZone z) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into garden_zones(garden_id, name, sunlight, sun_hours, note) values (?,?,?,?,?)")
                .params(gardenId, z.name(), z.sunlight(), z.sunHours(), z.note()).update();
    }

    @DeleteMapping("/gardens/{gardenId}/zones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeZone(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("delete from garden_zones where id = ? and garden_id = ?").params(id, gardenId).update();
    }

    @GetMapping("/gardens/{gardenId}/equipment")
    List<Equipment> equipment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql("select id, name, quantity, note from garden_equipment where garden_id = ? order by name")
                .param(gardenId).query(Equipment.class).list();
    }

    @PostMapping("/gardens/{gardenId}/equipment")
    @ResponseStatus(HttpStatus.CREATED)
    void addEquipment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId,
            @Valid @RequestBody NewEquipment e) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into garden_equipment(garden_id, name, quantity, note) values (?,?,?,?)")
                .params(gardenId, e.name(), e.quantity(), e.note()).update();
    }

    @DeleteMapping("/gardens/{gardenId}/equipment/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeEquipment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("delete from garden_equipment where id = ? and garden_id = ?").params(id, gardenId).update();
    }

    @GetMapping("/gardens/{gardenId}/photos")
    List<Photo> photos(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql("select id, caption, taken_on from garden_photos where garden_id = ? order by taken_on, created_at")
                .param(gardenId).query(Photo.class).list();
    }

    @PostMapping("/gardens/{gardenId}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    void addPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @RequestParam MultipartFile file,
            @RequestParam(required = false) String caption) throws IOException {
        UUID me = Current.id(jwt);
        access.require(me, gardenId, Role.EDITOR);
        if (caption != null && caption.length() > 200) throw ApiException.bad("Caption is too long");
        if (db.sql("select count(*) from garden_photos where garden_id = ?").param(gardenId)
                .query(Long.class).single() >= 50) throw ApiException.bad("A garden can hold 50 photos");
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        db.sql("insert into garden_photos(garden_id, file_key, caption, taken_on) values (?,?,?,?)")
                .params(gardenId, key, caption, clock.today(me)).update();
    }

    @GetMapping("/gardens/{gardenId}/photos/{id}/content")
    ResponseEntity<byte[]> photo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        String key = db.sql("select file_key from garden_photos where id = ? and garden_id = ?").params(id, gardenId)
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Photo"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .body(storage.get(key));
    }

    @DeleteMapping("/gardens/{gardenId}/photos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removePhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("delete from garden_photos where id = ? and garden_id = ?").params(id, gardenId).update();
    }

    /** A plain sum of visible problems, so the gardener can see why the number is what it is. */
    @GetMapping("/gardens/{gardenId}/health-score")
    Score score(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        UUID me = Current.id(jwt);
        access.require(me, gardenId, Role.VIEWER);
        long active = count("select count(*) from plants where garden_id = ? and status = 'ACTIVE'", gardenId);
        long lost = count("select count(*) from plants where garden_id = ? and status = 'LOST'", gardenId);
        if (active + lost == 0) return new Score(null, List.of());
        long overdue = db.sql("select count(*) from care_schedules s join plants p on p.id = s.plant_id "
                + "where p.garden_id = ? and p.status = 'ACTIVE' and s.enabled and s.next_due < ?")
                .params(gardenId, clock.today(me)).query(Long.class).single();
        long unresolved = count("select count(distinct p.id) from health_assessments h join plants p on p.id = h.plant_id "
                + "where p.garden_id = ? and p.status = 'ACTIVE' and h.created_at > now() - interval '60 days' "
                + "and coalesce(h.outcome, 'SAME') in ('SAME','WORSE')", gardenId);
        List<Factor> factors = new ArrayList<>();
        if (overdue > 0) factors.add(new Factor(overdue + " care task(s) overdue", -(int) Math.min(40, overdue * 5)));
        if (unresolved > 0) factors.add(new Factor(unresolved + " plant(s) with an open health problem",
                -(int) Math.min(30, unresolved * 10)));
        if (lost > 0) factors.add(new Factor(lost + " plant(s) lost", -(int) Math.round(30.0 * lost / (active + lost))));
        return new Score(Math.max(0, 100 + factors.stream().mapToInt(Factor::points).sum()), factors);
    }

    @GetMapping("/gardens/{gardenId}/weather")
    WeatherService.Report weather(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        var at = location(gardenId);
        return weather.report(at.latitude(), at.longitude());
    }

    private record At(Double latitude, Double longitude, String sunlight) {}

    private At location(UUID gardenId) {
        return db.sql("select latitude, longitude, sunlight from gardens where id = ?").param(gardenId)
                .query(At.class).single();
    }

    /** Sowing months from the catalogue, narrowed by the coming week's temperatures where known. */
    @GetMapping("/gardens/{gardenId}/planting-windows")
    Windows windows(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        UUID me = Current.id(jwt);
        access.require(me, gardenId, Role.VIEWER);
        At at = location(gardenId);
        Forecast f = weather.report(at.latitude(), at.longitude()).forecast();
        Double coldest = f == null ? null : f.days().stream().map(Forecast.Day::minC).filter(x -> x != null)
                .min(Double::compare).orElse(null);
        Double hottest = f == null ? null : f.days().stream().map(Forecast.Day::maxC).filter(x -> x != null)
                .max(Double::compare).orElse(null);
        String month = String.valueOf(clock.today(me).getMonthValue());
        record Row(UUID id, String commonName, String sunlight, String sowMonths, Double minTempC, Double maxTempC) {}
        List<Window> out = db.sql("select id, common_name, sunlight, sow_months, min_temp_c, max_temp_c from species "
                + "order by common_name").query(Row.class).list().stream()
                .filter(s -> Arrays.asList(s.sowMonths().split(",")).contains(month))
                .filter(s -> level(s.sunlight()) <= level(at.sunlight()))
                .filter(s -> coldest == null || s.minTempC() == null || coldest >= s.minTempC())
                .filter(s -> hottest == null || s.maxTempC() == null || hottest <= s.maxTempC())
                .map(s -> new Window(s.id(), s.commonName(), "Sowing month, suits this garden's light"))
                .toList();
        return new Windows(f == null
                ? "Sowing months for peninsular India. No forecast: add the garden's location and weather service."
                : "Sowing months for peninsular India, checked against the next week's temperatures.", out);
    }

    @PutMapping("/plants/{plantId}/growth-stage")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId, @Valid @RequestBody Stage in) {
        access.requirePlant(Current.id(jwt), plantId, Role.EDITOR);
        db.sql("update plants set growth_stage = ? where id = ?").params(in.stage(), plantId).update();
    }

    @GetMapping("/plants/{plantId}/growth-stage")
    Map<String, String> stage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId) {
        access.requirePlant(Current.id(jwt), plantId, Role.VIEWER);
        String stage = db.sql("select coalesce(growth_stage, '') from plants where id = ?").param(plantId)
                .query(String.class).single();
        return Map.of("stage", stage);
    }

    private long count(String sql, UUID gardenId) { return db.sql(sql).param(gardenId).query(Long.class).single(); }

    private static int level(String light) {
        return "LOW".equals(light) ? 0 : "PARTIAL".equals(light) ? 1 : 2;
    }
}
