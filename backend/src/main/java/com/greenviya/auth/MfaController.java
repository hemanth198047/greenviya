package com.greenviya.auth;

import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/account/mfa")
public class MfaController {
    record Code(String code) {}

    private final Mfa mfa;
    private final Audit audit;
    private final JdbcClient db;

    public MfaController(Mfa mfa, Audit audit, JdbcClient db) {
        this.mfa = mfa;
        this.audit = audit;
        this.db = db;
    }

    @GetMapping
    Map<String, Boolean> status(@AuthenticationPrincipal Jwt jwt) { return Map.of("enabled", mfa.enabled(Current.id(jwt))); }

    @PostMapping("/setup")
    Map<String, String> setup(@AuthenticationPrincipal Jwt jwt) {
        var me = Current.id(jwt);
        String secret = mfa.begin(me);
        String email = db.sql("select email from users where id = ?").param(me).query(String.class).single();
        return Map.of("secret", secret, "uri", "otpauth://totp/Greenviya:" + URLEncoder.encode(email, StandardCharsets.UTF_8)
                + "?secret=" + secret + "&issuer=Greenviya");
    }

    @PostMapping("/confirm")
    Map<String, List<String>> confirm(@AuthenticationPrincipal Jwt jwt, @RequestBody Code in) {
        var codes = mfa.confirm(Current.id(jwt), in.code());
        audit.log(Current.id(jwt), "MFA_ON", null);
        return Map.of("recoveryCodes", codes);
    }

    @PostMapping("/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void disable(@AuthenticationPrincipal Jwt jwt, @RequestBody Code in) {
        mfa.disable(Current.id(jwt), in.code());
        audit.log(Current.id(jwt), "MFA_OFF", null);
    }
}
