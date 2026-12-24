package com.greenviya.ai;

import com.greenviya.common.Current;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** What a person can see and clear about their AI use. */
@RestController
@RequestMapping("/api/v1/ai")
public class AiSettingsController {
    public record Status(boolean configured, int usedToday, int dailyLimit, int savedMessages) {}

    private final JdbcClient db;
    private final AiGateway ai;

    public AiSettingsController(JdbcClient db, AiGateway ai) {
        this.db = db;
        this.ai = ai;
    }

    @GetMapping("/status")
    Status status(@AuthenticationPrincipal Jwt jwt) {
        var me = Current.id(jwt);
        return new Status(ai.configured(),
                db.sql("select count(*)::int from ai_usage where user_id = ? and created_at > now() - interval '1 day'")
                        .param(me).query(Integer.class).single(),
                ai.dailyLimit(me),
                db.sql("select count(*)::int from ai_messages where user_id = ?").param(me).query(Integer.class).single());
    }

    @DeleteMapping("/history")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(@AuthenticationPrincipal Jwt jwt) {
        db.sql("delete from ai_messages where user_id = ?").param(Current.id(jwt)).update();
        db.sql("delete from ai_cache where user_id = ?").param(Current.id(jwt)).update();
    }
}
