package com.greenviya.kids;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Child profiles managed by the adult who owns the account. */
@RestController
@RequestMapping("/api/v1/kids")
public class KidsController {
    public record Kid(UUID id, String nickname, String ageBand, int activities, int days, String activitiesAllowed) {}
    record Allowed(@NotNull List<@Pattern(regexp = "MEMORY|QUIZ|HUNT|SEED") String> activities) {}
    record NewKid(@NotBlank @Size(max = 30) String nickname, @NotNull @Pattern(regexp = "UNDER_6|6_TO_9|10_TO_12") String ageBand) {}
    record Done(@NotNull @Pattern(regexp = "MEMORY|QUIZ|HUNT|SEED") String activity) {}

    private final JdbcClient db;

    public KidsController(JdbcClient db) { this.db = db; }

    @GetMapping
    List<Kid> list(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select k.id, k.nickname, k.age_band, count(a.kid_id)::int as activities, "
                + "count(distinct a.completed_on)::int as days, k.activities_allowed from kid_profiles k left join kid_activities a on a.kid_id = k.id "
                + "where k.user_id = ? group by k.id order by k.nickname").param(Current.id(jwt)).query(Kid.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewKid in) {
        if (list(jwt).size() >= 8) throw ApiException.bad("Up to eight profiles");
        db.sql("insert into kid_profiles(user_id, nickname, age_band) values (?,?,?)")
                .params(Current.id(jwt), in.nickname().trim(), in.ageBand()).update();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("delete from kid_profiles where id = ? and user_id = ?").params(id, Current.id(jwt)).update();
    }

    /** The grown-up chooses which games a child profile offers. */
    @PutMapping("/{id}/allowed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void allowed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Allowed in) {
        if (db.sql("update kid_profiles set activities_allowed = ? where id = ? and user_id = ?")
                .params(String.join(",", in.activities().stream().distinct().toList()), id, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Profile");
        }
    }

    @PostMapping("/{id}/activities")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void done(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Done in) {
        if (!db.sql("select exists(select 1 from kid_profiles where id = ? and user_id = ?)")
                .params(id, Current.id(jwt)).query(Boolean.class).single()) throw ApiException.notFound("Profile");
        db.sql("insert into kid_activities(kid_id, activity) values (?,?) on conflict do nothing")
                .params(id, in.activity()).update();
    }
}
