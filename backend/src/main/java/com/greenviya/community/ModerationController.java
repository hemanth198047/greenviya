package com.greenviya.community;

import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.community.GroupAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Reporting, blocking and group moderation. Content with three separate reports is hidden automatically. */
@com.greenviya.common.AdultOnly
@RestController
@RequestMapping("/api/v1")
public class ModerationController {
    private static final Map<String, String> TABLES =
            Map.of("POST", "posts", "COMMENT", "comments",
            "PLACE", "places", "OBSERVATION", "observations", "LISTING", "listings", "REVIEW", "reviews");

    record Report(@NotNull @Pattern(regexp = "POST|COMMENT|PLACE|OBSERVATION|LISTING|REVIEW") String targetType,
            @NotNull UUID targetId, @NotBlank @Size(max = 500) String reason) {}
    record Resolve(boolean hide) {}
    public record Reported(UUID id, String targetType, String content, String reason) {}
    public record Blocked(UUID userId, String displayName) {}

    private final JdbcClient db;
    private final GroupAccess access;
    private final Audit audit;

    public ModerationController(JdbcClient db, GroupAccess access, Audit audit) {
        this.db = db;
        this.access = access;
        this.audit = audit;
    }

    @PostMapping("/reports")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void report(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Report r) {
        UUID me = Current.id(jwt);
        requireVisible(me, r);
        db.sql("insert into reports(reporter_id, target_type, target_id, reason) values (?,?,?,?) on conflict do nothing")
                .params(me, r.targetType(), r.targetId(), r.reason()).update();
        long count = db.sql("select count(*) from reports where target_type = ? and target_id = ? and not resolved")
                .params(r.targetType(), r.targetId()).query(Long.class).single();
        if (count >= 3) hide(r.targetType(), r.targetId());
    }

    @GetMapping("/groups/{groupId}/reports")
    List<Reported> queue(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId) {
        access.require(Current.id(jwt), groupId, Role.MODERATOR);
        return db.sql("""
                select r.id, r.target_type, p.body as content, r.reason from reports r
                  join posts p on r.target_type = 'POST' and p.id = r.target_id where p.group_id = :g and not r.resolved
                union all
                select r.id, r.target_type, c.body, r.reason from reports r
                  join comments c on r.target_type = 'COMMENT' and c.id = r.target_id
                  join posts p on p.id = c.post_id where p.group_id = :g and not r.resolved""")
                .param("g", groupId).query(Reported.class).list();
    }

    @PostMapping("/groups/{groupId}/reports/{reportId}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void resolve(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID reportId,
            @RequestBody Resolve decision) {
        UUID me = Current.id(jwt);
        Reported found = queue(jwt, groupId).stream().filter(x -> x.id().equals(reportId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Report"));
        UUID target = db.sql("select target_id from reports where id = ?").param(found.id()).query(UUID.class).single();
        if (decision.hide()) hide(found.targetType(), target);
        else db.sql("update " + TABLES.get(found.targetType()) + " set hidden = false where id = ?").param(target).update();
        db.sql("update reports set resolved = true where target_type = ? and target_id = ?")
                .params(found.targetType(), target).update();
        audit.log(me, decision.hide() ? "CONTENT_HIDDEN" : "REPORT_DISMISSED", target.toString());
    }

    @GetMapping("/blocks")
    List<Blocked> blocks(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select u.id as user_id, u.display_name from blocks b join users u on u.id = b.blocked_id "
                + "where b.blocker_id = ?").param(Current.id(jwt)).query(Blocked.class).list();
    }

    @PutMapping("/users/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void block(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        if (me.equals(id)) throw ApiException.bad("You cannot block yourself");
        db.sql("insert into blocks(blocker_id, blocked_id) select ?, id from users where id = ? on conflict do nothing")
                .params(me, id).update();
        db.sql("delete from follows where (follower_id = ? and followed_id = ?) or (follower_id = ? and followed_id = ?)")
                .params(me, id, id, me).update();
    }

    @DeleteMapping("/users/{id}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unblock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("delete from blocks where blocker_id = ? and blocked_id = ?").params(Current.id(jwt), id).update();
    }

    private void hide(String type, UUID id) {
        db.sql("update " + TABLES.get(type) + " set hidden = true where id = ?").param(id).update();
    }

    /** People can only report what they are able to see. */
    private void requireVisible(UUID me, Report r) {
        switch (r.targetType()) {
            case "POST" -> access.requireReadable(me, one("select group_id from posts where id = ?", r.targetId()));
            case "COMMENT" -> access.requireReadable(me, one(
                    "select p.group_id from comments c join posts p on p.id = c.post_id where c.id = ?", r.targetId()));
            case "PLACE" -> one("select id from places where id = ?", r.targetId());
            case "LISTING" -> one("select l.id from listings l join businesses b on b.id = l.business_id "
                    + "where l.id = ? and b.status = 'APPROVED'", r.targetId());
            case "REVIEW" -> one("select id from reviews where id = ?", r.targetId());
            default -> one("select id from observations where id = ? and shared", r.targetId());
        }
    }

    private UUID one(String sql, UUID id) {
        return db.sql(sql).param(id).query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Content"));
    }
}
