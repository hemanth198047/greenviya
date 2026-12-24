package com.greenviya.biodiversity;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.community.Safety;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.OffsetDateTime;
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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Wildlife and plant observations. Private unless shared. Other people never receive exact coordinates:
 * they are rounded to about 11 km. For sensitive species the coordinates, habitat and notes are withheld.
 */
@com.greenviya.common.AdultOnly
@RestController
@RequestMapping("/api/v1/observations")
public class ObservationController {
    public record Observation(UUID id, UUID observerId, String observer, boolean mine, String taxonGroup, String name,
            OffsetDateTime observedAt, Double latitude, Double longitude, boolean locationProtected, String habitat,
            String notes, boolean hasPhoto, boolean shared, String communityName, int agreeing) {}
    record Input(@NotNull @Pattern(regexp = "BIRD|BUTTERFLY|INSECT|TREE|WILDFLOWER|FUNGUS|MAMMAL|REPTILE|AMPHIBIAN|OTHER") String taxonGroup,
            @Size(max = 120) String name, @NotNull @PastOrPresent OffsetDateTime observedAt,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude, @Size(max = 200) String habitat,
            @Size(max = 2000) String notes, boolean shared, boolean sensitive, @Size(max = 64) String clientRef) {}
    record Identify(@NotBlank @Size(max = 120) String name) {}
    public record ChecklistEntry(String name, String taxonGroup, int sightings) {}
    public record Month(int month, int count) {}

    private static final String SELECT = """
            with seen as (
              select o.*, u.display_name,
                (o.sensitive
                  or exists(select 1 from sensitive_taxa s where s.term = lower(trim(o.name)))
                  or exists(select 1 from identifications i join sensitive_taxa s on s.term = lower(trim(i.name))
                            where i.observation_id = o.id)) as protected,
                (select lower(trim(i.name)) from identifications i where i.observation_id = o.id
                   group by lower(trim(i.name)) order by count(*) desc, lower(trim(i.name)) limit 1) as top_name
              from observations o join users u on u.id = o.user_id
              where (o.user_id = :u or (o.shared and not o.hidden
                and not exists(select 1 from blocks b where (b.blocker_id = :u and b.blocked_id = o.user_id)
                               or (b.blocked_id = :u and b.blocker_id = o.user_id))))
            )
            select id, user_id as observer_id, display_name as observer, user_id = :u as mine, taxon_group, name,
              observed_at,
              case when user_id = :u then latitude when protected then null else round(latitude::numeric, 1)::float8 end as latitude,
              case when user_id = :u then longitude when protected then null else round(longitude::numeric, 1)::float8 end as longitude,
              protected as location_protected,
              case when user_id = :u or not protected then habitat end as habitat,
              case when user_id = :u or not protected then notes end as notes,
              file_key is not null as has_photo, shared, top_name as community_name,
              (select count(*) from identifications i where i.observation_id = seen.id
                 and lower(trim(i.name)) = seen.top_name) as agreeing
            from seen
            """;

    private final JdbcClient db;
    private final FileStorage storage;
    private final Safety safety;

    public ObservationController(JdbcClient db, FileStorage storage, Safety safety) {
        this.db = db;
        this.storage = storage;
        this.safety = safety;
    }

    @GetMapping
    List<Observation> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "false") boolean mine,
            @RequestParam(defaultValue = "") String group) {
        return db.sql(SELECT + " where (not :mine or user_id = :u) and (:g = '' or taxon_group = :g) "
                + "order by observed_at desc limit 100")
                .param("u", Current.id(jwt)).param("mine", mine).param("g", group)
                .query(Observation.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        if (in.clientRef() != null) {
            var sent = db.sql("select id from observations where user_id = ? and client_ref = ?").params(me, in.clientRef())
                    .query(UUID.class).optional();
            if (sent.isPresent()) return Map.of("id", sent.get());
        }
        safety.check(me, "observations", "user_id", 60, in.notes());
        UUID id = db.sql("insert into observations(user_id, taxon_group, name, observed_at, latitude, longitude, habitat, "
                + "notes, shared, sensitive, client_ref) values (?,?,?,?,?,?,?,?,?,?,?) returning id")
                .params(me, in.taxonGroup(), in.name(), in.observedAt(), in.latitude(), in.longitude(), in.habitat(),
                        in.notes(), in.shared(), in.sensitive(), in.clientRef())
                .query(UUID.class).single();
        return Map.of("id", id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (db.sql("delete from observations where id = ? and user_id = ?").params(id, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Observation");
        }
    }

    @PostMapping("/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void photo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestParam MultipartFile file)
            throws IOException {
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        if (db.sql("update observations set file_key = ? where id = ? and user_id = ? and file_key is null")
                .params(key, id, Current.id(jwt)).update() == 0) {
            storage.delete(key);
            throw ApiException.bad("A photo cannot be added to this observation");
        }
    }

    @GetMapping("/{id}/photo")
    ResponseEntity<byte[]> photo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        visible(Current.id(jwt), id);
        String key = db.sql("select file_key from observations where id = ? and file_key is not null").param(id)
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Photo"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .body(storage.get(key));
    }

    /** One suggestion per person; sending another replaces it. */
    @PutMapping("/{id}/identification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void identify(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Identify in) {
        visible(Current.id(jwt), id);
        db.sql("insert into identifications(observation_id, user_id, name) values (?,?,?) "
                + "on conflict (observation_id, user_id) do update set name = excluded.name")
                .params(id, Current.id(jwt), in.name().trim()).update();
    }

    @GetMapping("/checklist")
    List<ChecklistEntry> checklist(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select min(trim(name)) as name, taxon_group, count(*) as sightings from observations "
                + "where user_id = ? and name is not null and trim(name) <> '' "
                + "group by lower(trim(name)), taxon_group order by 1").param(Current.id(jwt))
                .query(ChecklistEntry.class).list();
    }

    /** The viewer's own sightings by calendar month, across all years. */
    @GetMapping("/trends")
    List<Month> trends(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select extract(month from o.observed_at at time zone p.time_zone)::int as month, count(*) as count "
                + "from observations o join profiles p on p.user_id = o.user_id where o.user_id = ? "
                + "group by 1 order by 1").param(Current.id(jwt)).query(Month.class).list();
    }

    private void visible(UUID me, UUID id) {
        boolean ok = db.sql(SELECT + " where id = :id").param("u", me).param("id", id)
                .query(Observation.class).optional().isPresent();
        if (!ok) throw ApiException.notFound("Observation");
    }
}
