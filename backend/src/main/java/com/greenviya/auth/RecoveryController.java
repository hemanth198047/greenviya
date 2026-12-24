package com.greenviya.auth;

import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class RecoveryController {
    record Forgot(@NotBlank @Email @Size(max = 254) String email) {}
    record Reset(@NotBlank @Size(max = 100) String token, @NotBlank @Size(min = 10, max = 72) String password) {}
    record Verify(@NotBlank @Size(max = 100) String token) {}

    private final JdbcClient db;
    private final AccountEmails emails;
    private final PasswordEncoder passwords;
    private final Audit audit;

    public RecoveryController(JdbcClient db, AccountEmails emails, PasswordEncoder passwords, Audit audit) {
        this.db = db;
        this.emails = emails;
        this.passwords = passwords;
        this.audit = audit;
    }

    /** The reply is the same whether or not the address has an account. */
    @PostMapping("/auth/forgot")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forgot(@Valid @RequestBody Forgot in) {
        if (!emails.configured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email is not set up on this server, so passwords cannot be reset by email");
        }
        db.sql("select id from users where lower(email) = lower(?)").param(in.email().trim()).query(UUID.class)
                .optional().ifPresent(emails::sendReset);
    }

    /** Signs every device out, since whoever had the old password may still be signed in. */
    @PostMapping("/auth/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void reset(@Valid @RequestBody Reset in) {
        Passwords.requireAcceptable(in.password(), null);
        UUID user = consume(in.token(), "RESET");
        db.sql("update users set password_hash = ?, email_verified_at = coalesce(email_verified_at, now()) where id = ?")
                .params(passwords.encode(in.password()), user).update();
        db.sql("update refresh_tokens set revoked = true where user_id = ?").param(user).update();
        db.sql("delete from push_tokens where user_id = ?").param(user).update();
        audit.log(user, "PASSWORD_RESET", null);
    }

    @PostMapping("/auth/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void verify(@Valid @RequestBody Verify in) {
        db.sql("update users set email_verified_at = now() where id = ?").param(consume(in.token(), "VERIFY")).update();
    }

    @GetMapping("/me/email")
    Map<String, Boolean> status(@AuthenticationPrincipal Jwt jwt) {
        boolean verified = db.sql("select email_verified_at is not null from users where id = ?")
                .param(Current.id(jwt)).query(Boolean.class).single();
        return Map.of("verified", verified, "available", emails.configured());
    }

    @PostMapping("/me/email/verification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resend(@AuthenticationPrincipal Jwt jwt) {
        if (!emails.configured()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Email is not set up on this server");
        emails.sendVerification(Current.id(jwt));
    }

    private UUID consume(String token, String purpose) {
        return db.sql("delete from email_tokens where token_hash = ? and purpose = ? and expires_at > now() returning user_id")
                .params(Tokens.sha256(token), purpose).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.bad("This link has expired or was already used"));
    }
}
