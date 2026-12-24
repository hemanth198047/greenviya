package com.greenviya.ai;

import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/ai/consent")
public class ConsentController {
    record Consent(boolean granted) {}

    private final JdbcClient db;
    private final Audit audit;

    public ConsentController(JdbcClient db, Audit audit) {
        this.db = db;
        this.audit = audit;
    }

    @GetMapping
    Map<String, Boolean> get(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("granted", db.sql("select ai_consent from profiles where user_id = ?").param(Current.id(jwt))
                .query(Boolean.class).single());
    }

    @PutMapping
    Map<String, Boolean> set(@AuthenticationPrincipal Jwt jwt, @RequestBody Consent c) {
        UUID me = Current.id(jwt);
        db.sql("update profiles set ai_consent = ? where user_id = ?").params(c.granted(), me).update();
        audit.log(me, "AI_CONSENT", String.valueOf(c.granted()));
        return get(jwt);
    }
}
