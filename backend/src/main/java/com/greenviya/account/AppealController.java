package com.greenviya.account;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** A suspended person can ask for the decision to be looked at again. */
@RestController
@RequestMapping("/api/v1")
public class AppealController {
    record Message(@NotBlank @Size(max = 2000) String message) {}
    record Answer(boolean restore, @Size(max = 1000) String answer) {}
    public record Appeal(UUID id, String email, String message, String status, String answer, OffsetDateTime createdAt) {}

    private static final String SELECT = "select a.id, u.email, a.message, a.status, a.answer, a.created_at "
            + "from suspension_appeals a join users u on u.id = a.user_id ";

    private final JdbcClient db;
    private final Audit audit;

    public AppealController(JdbcClient db, Audit audit) {
        this.db = db;
        this.audit = audit;
    }

    @GetMapping("/me/appeal")
    Map<String, Object> mine(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        boolean suspended = db.sql("select suspended_at is not null from users where id = ?").param(me).query(Boolean.class).single();
        return Map.of("suspended", suspended, "appeals", db.sql(SELECT + "where a.user_id = ? order by a.created_at desc limit 5")
                .param(me).query(Appeal.class).list());
    }

    @PostMapping("/me/appeal")
    @ResponseStatus(HttpStatus.CREATED)
    void appeal(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Message in) {
        if (db.sql("insert into suspension_appeals(user_id, message) select id, ? from users where id = ? "
                + "and suspended_at is not null on conflict do nothing").params(in.message().trim(), Current.id(jwt)).update() == 0) {
            throw ApiException.bad("There is no suspension to appeal, or an appeal is already waiting");
        }
    }

    @AdminOnly("MODERATION")
    @GetMapping("/admin/appeals")
    List<Appeal> open() { return db.sql(SELECT + "where a.status = 'OPEN' order by a.created_at").query(Appeal.class).list(); }

    @AdminOnly("MODERATION")
    @PostMapping("/admin/appeals/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void answer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Answer in) {
        UUID user = db.sql("update suspension_appeals set status = ?, answer = ? where id = ? and status = 'OPEN' returning user_id")
                .params(in.restore() ? "RESTORED" : "UPHELD", in.answer(), id).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Appeal"));
        if (in.restore()) db.sql("update users set suspended_at = null where id = ?").param(user).update();
        audit.log(Current.id(jwt), in.restore() ? "APPEAL_RESTORED" : "APPEAL_UPHELD", user.toString());
    }
}
