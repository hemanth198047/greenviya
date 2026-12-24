package com.greenviya.account;

import com.greenviya.auth.AuthService;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Data export and account deletion. */
@RestController
@RequestMapping("/api/v1/account")
public class AccountController {
    record Delete(@NotBlank String password) {}

    private static final String MY_GARDENS = "select garden_id from garden_members where user_id = :u and role = 'OWNER'";
    private static final String MY_PLANTS = "select id from plants where garden_id in (" + MY_GARDENS + ")";

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final Audit audit;

    public AccountController(JdbcClient db, PasswordEncoder passwords, Audit audit) {
        this.db = db;
        this.passwords = passwords;
        this.audit = audit;
    }

    /** Each section is JSON built by the database, so dates and ids export in standard form. */
    @GetMapping(value = "/export", produces = "application/json")
    ResponseEntity<String> export(@AuthenticationPrincipal Jwt jwt) {
        Map<String, String> sections = new LinkedHashMap<>();
        sections.put("account", "select email, display_name, created_at from users where id = :u");
        sections.put("profile", "select * from profiles where user_id = :u");
        sections.put("ownedGardens", "select * from gardens where id in (" + MY_GARDENS + ")");
        sections.put("plants", "select * from plants where garden_id in (" + MY_GARDENS + ")");
        sections.put("careEvents", "select * from care_events where user_id = :u or plant_id in (" + MY_PLANTS + ")");
        sections.put("measurements", "select * from growth_measurements where plant_id in (" + MY_PLANTS + ")");
        sections.put("harvests", "select * from harvests where plant_id in (" + MY_PLANTS + ")");
        sections.put("healthAssessments", "select * from health_assessments where plant_id in (" + MY_PLANTS + ")");
        sections.put("photos", "select id, plant_id, caption, taken_on from photos where plant_id in (" + MY_PLANTS + ")");
        sections.put("expenses", "select * from expenses where garden_id in (" + MY_GARDENS + ")");
        sections.put("soilTests", "select * from soil_tests where garden_id in (" + MY_GARDENS + ")");
        sections.put("compost", "select * from compost_batches where garden_id in (" + MY_GARDENS + ")");
        sections.put("tasks", "select * from tasks where user_id = :u");
        sections.put("journal", "select * from journal_entries where user_id = :u");
        sections.put("notifications", "select * from notifications where user_id = :u");
        sections.put("companionMessages", "select role, content, created_at from ai_messages where user_id = :u");

        sections.put("groupMemberships", "select group_id, role, joined_at from group_members where user_id = :u");
        sections.put("posts", "select group_id, kind, body, created_at from posts where author_id = :u");
        sections.put("comments", "select post_id, body, created_at from comments where author_id = :u");
        sections.put("follows", "select followed_id from follows where follower_id = :u");
        sections.put("blocks", "select blocked_id from blocks where blocker_id = :u");
        sections.put("observations", "select * from observations where user_id = :u");
        sections.put("identifications", "select observation_id, name from identifications where user_id = :u");
        sections.put("placesAdded", "select * from places where created_by = :u");
        sections.put("placeVisits", "select * from place_visits where user_id = :u");
        sections.put("lessonProgress", "select * from lesson_progress where user_id = :u");
        sections.put("quizAttempts", "select * from quiz_attempts where user_id = :u");

        UUID me = Current.id(jwt);
        StringBuilder out = new StringBuilder("{");
        sections.forEach((name, query) -> {
            String rows = db.sql("select coalesce(json_agg(t), '[]')::text from (" + query + ") t")
                    .param("u", me).query(String.class).single();
            if (out.length() > 1) out.append(',');
            out.append('"').append(name).append("\":").append(rows);
        });
        audit.log(me, "DATA_EXPORT", null);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=greenviya-data.json")
                .body(out.append('}').toString());
    }

    /** Permanently deletes the account, owned gardens and their contents. */
    @PostMapping("/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void delete(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Delete d) {
        UUID me = Current.id(jwt);
        AuthService.requireBcryptSafe(d.password());
        String hash = db.sql("select password_hash from users where id = ?").param(me).query(String.class)
                .optional().orElseThrow(() -> ApiException.notFound("Account"));
        if (!passwords.matches(d.password(), hash)) throw ApiException.bad("Password is incorrect");
        List<UUID> owned = db.sql(MY_GARDENS).param("u", me).query(UUID.class).list();
        owned.forEach(g -> db.sql("delete from gardens where id = ?").param(g).update());
        // Hand owned groups to the longest-standing moderator or member; delete groups left empty.
        List<UUID> groups = db.sql("select group_id from group_members where user_id = ? and role = 'OWNER'")
                .param(me).query(UUID.class).list();
        for (UUID group : groups) {
            var heir = db.sql("select user_id from group_members where group_id = ? and user_id <> ? "
                    + "order by (role = 'MODERATOR') desc, joined_at limit 1").params(group, me).query(UUID.class).optional();
            if (heir.isPresent()) {
                db.sql("update group_members set role = 'OWNER' where group_id = ? and user_id = ?")
                        .params(group, heir.get()).update();
            } else {
                db.sql("delete from groups where id = ?").param(group).update();
            }
        }
        db.sql("update shared_items set borrower_id = null where borrower_id = ?").param(me).update();
        db.sql("delete from users where id = ?").param(me).update();
        audit.log(me, "ACCOUNT_DELETED", null);
    }
}
