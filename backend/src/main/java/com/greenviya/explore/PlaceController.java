package com.greenviya.explore;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.community.Safety;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Nature places contributed by users; details are not independently verified. */
@com.greenviya.common.AdultOnly
@RestController
@RequestMapping("/api/v1/places")
public class PlaceController {
    public record Place(UUID id, String name, String category, String description, String locality, double latitude,
            double longitude, String accessibility, String visitingInfo, boolean mine, boolean favourite,
            int myVisits, Double distanceKm) {}
    record Input(@NotBlank @Size(max = 150) String name,
            @NotNull @Pattern(regexp = "PUBLIC_GARDEN|BOTANICAL_GARDEN|PARK|FOREST|TRAIL|BIRDWATCHING|BUTTERFLY_PARK|SANCTUARY|NATIONAL_PARK|NURSERY|COMMUNITY_GARDEN|PROJECT|EDUCATION_CENTRE") String category,
            @NotBlank @Size(max = 2000) String description, @Size(max = 120) String locality,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Size(max = 500) String accessibility, @Size(max = 500) String visitingInfo) {}
    record Visit(@NotNull LocalDate visitedOn, @Size(max = 500) String note) {}

    private final JdbcClient db;
    private final Safety safety;

    public PlaceController(JdbcClient db, Safety safety) {
        this.db = db;
        this.safety = safety;
    }

    @GetMapping
    List<Place> search(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "") String category, @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lon, @RequestParam(defaultValue = "false") boolean favourites,
            @RequestParam(required = false) Double radiusKm) {
        return db.sql("""
                select * from (
                  select p.id, p.name, p.category, p.description, p.locality, p.latitude, p.longitude, p.accessibility,
                    p.visiting_info, coalesce(p.created_by = :u, false) as mine,
                    exists(select 1 from place_favourites f where f.place_id = p.id and f.user_id = :u) as favourite,
                    (select count(*) from place_visits v where v.place_id = p.id and v.user_id = :u) as my_visits,
                    case when cast(:lat as double precision) is null or cast(:lon as double precision) is null then null
                      else 12742 * asin(least(1, sqrt(
                        power(sin(radians(p.latitude - cast(:lat as double precision)) / 2), 2)
                        + cos(radians(cast(:lat as double precision))) * cos(radians(p.latitude))
                          * power(sin(radians(p.longitude - cast(:lon as double precision)) / 2), 2)))) end as distance_km
                  from places p
                  where not p.hidden and (:c = '' or p.category = :c)
                    and (lower(p.name) like :q or lower(coalesce(p.locality, '')) like :q)
                ) x where (not :fav or x.favourite)
                  and (cast(:r as double precision) is null or x.distance_km <= cast(:r as double precision))
                order by x.distance_km nulls last, x.name limit 100""")
                .param("u", Current.id(jwt)).param("q", "%" + q.trim().toLowerCase() + "%").param("c", category)
                .param("lat", lat).param("lon", lon).param("fav", favourites).param("r", radiusKm)
                .query(Place.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        safety.check(me, "places", "created_by", 10, in.description());
        db.sql("insert into places(created_by, name, category, description, locality, latitude, longitude, "
                + "accessibility, visiting_info) values (?,?,?,?,?,?,?,?,?)")
                .params(me, in.name(), in.category(), in.description(), in.locality(), in.latitude(), in.longitude(),
                        in.accessibility(), in.visitingInfo()).update();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (db.sql("delete from places where id = ? and created_by = ?").params(id, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Place");
        }
    }

    @PutMapping("/{id}/favourite")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void favourite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestParam boolean on) {
        UUID me = Current.id(jwt);
        if (on) {
            db.sql("insert into place_favourites(place_id, user_id) select id, ? from places where id = ? "
                    + "on conflict do nothing").params(me, id).update();
        } else {
            db.sql("delete from place_favourites where place_id = ? and user_id = ?").params(id, me).update();
        }
    }

    @PostMapping("/{id}/visits")
    @ResponseStatus(HttpStatus.CREATED)
    void visit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Visit v) {
        if (db.sql("insert into place_visits(place_id, user_id, visited_on, note) select id, ?, ?, ? from places "
                + "where id = ?").params(Current.id(jwt), v.visitedOn(), v.note(), id).update() == 0) {
            throw ApiException.notFound("Place");
        }
    }
}
