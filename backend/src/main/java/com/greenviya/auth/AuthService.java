package com.greenviya.auth;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import com.greenviya.common.Audit;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    public record Session(String accessToken, String refreshToken) {}
    private record UserRow(UUID id, String passwordHash) {}
    private record RefreshRow(UUID id, UUID userId, UUID familyId, OffsetDateTime expiresAt,
                              OffsetDateTime usedAt, boolean revoked) {}

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final AppProperties props;
    private final Audit audit;
    private final String dummyHash;

    public AuthService(JdbcClient db, PasswordEncoder passwords, JwtEncoder jwt, AppProperties props, Audit audit) {
        this.db = db;
        this.passwords = passwords;
        this.jwt = jwt;
        this.props = props;
        this.audit = audit;
        this.dummyHash = passwords.encode(Tokens.random());
    }

    @Transactional
    public Session register(String email, String password, String displayName) {
        requireBcryptSafe(password);
        UUID id;
        try {
            id = db.sql("insert into users(email, password_hash, display_name, adult_confirmed_at) "
                    + "values (?,?,?, now()) returning id")
                    .params(email.trim().toLowerCase(Locale.ROOT), passwords.encode(password), displayName.trim())
                    .query(UUID.class).single();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        db.sql("insert into profiles(user_id) values (?)").param(id).update();
        db.sql("insert into notification_preferences(user_id) values (?)").param(id).update();
        audit.log(id, "REGISTER", null);
        return issue(id, UUID.randomUUID());
    }

    @Transactional
    public Session login(String email, String password) {
        var user = db.sql("select id, password_hash from users where lower(email) = lower(?)")
                .param(email.trim()).query(UserRow.class).optional();
        // Always run one hash comparison so response time does not reveal whether the account exists.
        boolean ok = passwords.matches(password, user.map(UserRow::passwordHash).orElse(dummyHash));
        if (user.isEmpty() || !ok) throw ApiException.unauthorized("Email or password is incorrect");
        if (db.sql("select suspended_at is not null from users where id = ?").param(user.get().id())
                .query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is suspended");
        }
        audit.log(user.get().id(), "LOGIN", null);
        return issue(user.get().id(), UUID.randomUUID());
    }

    /** Rotates the refresh token. Reuse of a spent token revokes the whole family. */
    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String token) {
        RefreshRow row = db.sql("select id, user_id, family_id, expires_at, used_at, revoked "
                        + "from refresh_tokens where token_hash = ? for update")
                .param(Tokens.sha256(token)).query(RefreshRow.class).optional()
                .orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (row.usedAt() != null) {
            revokeFamily(row.familyId());
            audit.log(row.userId(), "REFRESH_REUSE_DETECTED", null);
            throw ApiException.unauthorized("Session expired");
        }
        if (row.revoked() || row.expiresAt().isBefore(OffsetDateTime.now())) {
            throw ApiException.unauthorized("Session expired");
        }
        db.sql("update refresh_tokens set used_at = now() where id = ?").param(row.id()).update();
        return issue(row.userId(), row.familyId());
    }

    public void logout(String token) {
        db.sql("select family_id from refresh_tokens where token_hash = ?").param(Tokens.sha256(token))
                .query(UUID.class).optional().ifPresent(this::revokeFamily);
    }

    public static void requireBcryptSafe(String password) {
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw ApiException.bad("Password is too long");
        }
    }

    private void revokeFamily(UUID familyId) {
        db.sql("update refresh_tokens set revoked = true where family_id = ?").param(familyId).update();
    }

    private Session issue(UUID userId, UUID familyId) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(userId.toString()).issuedAt(now)
                .expiresAt(now.plus(props.security().accessTokenMinutes(), ChronoUnit.MINUTES)).build();
        String access = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        String refresh = Tokens.random();
        db.sql("insert into refresh_tokens(user_id, family_id, token_hash, expires_at) values (?,?,?,?)")
                .params(userId, familyId, Tokens.sha256(refresh),
                        OffsetDateTime.now(ZoneOffset.UTC).plusDays(props.security().refreshTokenDays()))
                .update();
        return new Session(access, refresh);
    }
}
