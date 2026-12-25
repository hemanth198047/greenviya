package com.greenviya.community;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** A profile other signed-in people can see only after its owner turns it on. */
@AdultOnly
@RestController
@RequestMapping("/api/v1")
public class PublicProfileController {
    public record Mine(boolean visible, String bio) {}
    record Input(boolean visible, @Size(max = 500) String bio) {}
    public record Profile(UUID userId, String displayName, String bio, String expertField, long observations,
            double volunteerHours) {}

    private final JdbcClient db;

    public PublicProfileController(JdbcClient db) { this.db = db; }

    @GetMapping("/me/public-profile")
    Mine mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select public_profile as visible, bio from users where id = ?").param(Current.id(jwt))
                .query(Mine.class).single();
    }

    @PutMapping("/me/public-profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        db.sql("update users set public_profile = ?, bio = ? where id = ?")
                .params(in.visible(), in.bio() == null || in.bio().isBlank() ? null : in.bio().trim(), Current.id(jwt))
                .update();
    }

    @GetMapping("/users/{id}/profile")
    Profile view(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return db.sql("""
                select u.id as user_id, u.display_name, u.bio, u.expert_field,
                  (select count(*) from observations o where o.user_id = u.id and o.shared
                     and not o.hidden) as observations,
                  (select coalesce(sum(s.hours), 0) from signups s where s.user_id = u.id and s.attended)::float8
                     as volunteer_hours
                from users u where u.id = :id and u.suspended_at is null and (u.id = :me or (u.public_profile
                  and not exists(select 1 from blocks b where (b.blocker_id = :me and b.blocked_id = u.id)
                     or (b.blocker_id = u.id and b.blocked_id = :me))))""")
                .param("id", id).param("me", Current.id(jwt)).query(Profile.class).optional()
                .orElseThrow(() -> ApiException.notFound("Profile"));
    }
}
