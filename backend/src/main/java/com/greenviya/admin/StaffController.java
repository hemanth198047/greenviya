package com.greenviya.admin;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Full administrators give narrower roles to other accounts. */
@RestController
@RequestMapping("/api/v1")
public class StaffController {
    public record Member(UUID userId, String email, String role) {}
    record Grant(@NotBlank String email, @NotNull @Pattern(regexp = "SUPPORT|MODERATION|CONTENT") String role) {}

    private final JdbcClient db;
    private final Audit audit;

    public StaffController(JdbcClient db, Audit audit) {
        this.db = db;
        this.audit = audit;
    }

    @GetMapping("/me/roles")
    List<String> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select role from staff_roles where user_id = ? order by role").param(Current.id(jwt))
                .query(String.class).list();
    }

    @AdminOnly
    @GetMapping("/admin/staff")
    List<Member> list() {
        return db.sql("select s.user_id, u.email, s.role from staff_roles s join users u on u.id = s.user_id order by u.email, s.role")
                .query(Member.class).list();
    }

    @AdminOnly
    @PostMapping("/admin/staff")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void grant(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Grant in) {
        if (db.sql("insert into staff_roles(user_id, role) select id, ? from users where lower(email) = lower(?) on conflict do nothing")
                .params(in.role(), in.email().trim()).update() == 0
                && !db.sql("select exists(select 1 from users where lower(email) = lower(?))").param(in.email().trim())
                        .query(Boolean.class).single()) {
            throw ApiException.notFound("Account");
        }
        audit.log(Current.id(jwt), "STAFF_GRANT", in.role() + " " + in.email().trim());
    }

    @AdminOnly
    @DeleteMapping("/admin/staff/{userId}/{role}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @PathVariable String role) {
        db.sql("delete from staff_roles where user_id = ? and role = ?").params(userId, role).update();
        audit.log(Current.id(jwt), "STAFF_REVOKE", role + " " + userId);
    }
}
