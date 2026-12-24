package com.greenviya.plan;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Subscription foundation: plans and what they allow. There is no billing; an administrator assigns plans. */
@RestController
@RequestMapping("/api/v1")
public class PlanController {
    public static final int PLUS_AI_MULTIPLIER = 5;
    record Change(@NotNull @Pattern(regexp = "FREE|PLUS|FAMILY|PROFESSIONAL|COMMUNITY|ENTERPRISE") String plan) {}

    private final JdbcClient db;
    private final Audit audit;
    private final int aiLimit;

    public PlanController(JdbcClient db, Audit audit, AppProperties props) {
        this.db = db;
        this.audit = audit;
        this.aiLimit = props.ai().dailyLimit();
    }

    @GetMapping("/me/plan")
    Map<String, Object> mine(@AuthenticationPrincipal Jwt jwt) {
        String plan = db.sql("select case when plan_expires_at < now() then 'FREE' else plan end from users where id = ?").param(Current.id(jwt)).query(String.class).single();
        return Map.of("plan", plan, "aiRequestsPerDay", "FREE".equals(plan) ? aiLimit : aiLimit * PLUS_AI_MULTIPLIER);
    }

    @AdminOnly
    @PutMapping("/admin/users/{id}/plan")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Change in) {
        if (db.sql("update users set plan = ?, plan_expires_at = null where id = ?").params(in.plan(), id).update() == 0) {
            throw ApiException.notFound("Account");
        }
        audit.log(Current.id(jwt), "PLAN_" + in.plan(), id.toString());
    }
}
