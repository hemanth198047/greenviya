package com.greenviya.notification;

import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/me/push-tokens")
public class PushController {
    record Token(@NotNull @Pattern(regexp = "Expo(nent)?PushToken\\[[A-Za-z0-9_\\-]{5,100}\\]") String token) {}

    private final JdbcClient db;

    public PushController(JdbcClient db) { this.db = db; }

    /** A device belongs to whoever signed in on it last. */
    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Token in) {
        db.sql("insert into push_tokens(token, user_id) values (?,?) on conflict (token) do update set user_id = excluded.user_id")
                .params(in.token(), Current.id(jwt)).update();
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Token in) {
        db.sql("delete from push_tokens where token = ? and user_id = ?").params(in.token(), Current.id(jwt)).update();
    }
}
