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
    private final AccountEmails emails;
    private final GoogleSignIn google;
    private final LoginThrottle throttle;
    private final Mfa mfa;

    public AuthService(JdbcClient db, PasswordEncoder passwords, JwtEncoder jwt, AppProperties props, Audit audit,
                       AccountEmails emails, GoogleSignIn google, LoginThrottle throttle, Mfa mfa) {
        this.mfa = mfa;
        this.throttle = throttle;
        this.emails = emails;
        this.google = google;
        this.db = db;
        this.passwords = passwords;
        this.jwt = jwt;
        this.props = props;
        this.audit = audit;
        this.dummyHash = passwords.encode(Tokens.random());
    }

    @Transactional
    public Session register(String email, String password, String displayName) {
        Passwords.requireAcceptable(password, email);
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
        emails.sendVerification(id);
        return issue(id, UUID.randomUUID());
    }

    @Transactional
    public Session login(String email, String password, String code) {
        throttle.check(email);
        var user = db.sql("select id, password_hash from users where lower(email) = lower(?)")
                .param(email.trim()).query(UserRow.class).optional();
        // Always run one hash comparison so response time does not reveal whether the account exists.
        boolean ok = passwords.matches(password, user.map(UserRow::passwordHash).orElse(dummyHash));
        if (user.isEmpty() || !ok) {
            throttle.failed(email);
            throw ApiException.unauthorized("Email or password is incorrect");
        }
        // Asked for only after the password is right, and counted like a wrong password.
        if (mfa.enabled(user.get().id()) && !mfa.accepts(user.get().id(), code)) {
            if (code != null && !code.isBlank()) throttle.failed(email);
            throw ApiException.unauthorized("Enter the code from your authenticator app, or a recovery code");
        }
        throttle.succeeded(email);
        if (db.sql("select suspended_at is not null from users where id = ?").param(user.get().id())
                .query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is suspended");
        }
        audit.log(user.get().id(), "LOGIN", null);
        return issue(user.get().id(), UUID.randomUUID());
    }

    /**
     * Signs in with a Google ID token. An existing account is joined only where Google is authoritative for the
     * address. If that account never confirmed the address, whoever made it may not own it, so its password and
     * sessions are discarded.
     */
    @Transactional
    public Session google(String credential, boolean adultConfirmed, String code) {
        var token = google.verify(credential);
        String email = token.getClaimAsString("email").toLowerCase(Locale.ROOT);
        String sub = token.getSubject();
        record Existing(UUID id, boolean verified, boolean suspended, boolean linked) {}
        String select = "select id, email_verified_at is not null as verified, suspended_at is not null as suspended, "
                + "google_sub is not null as linked from users where ";
        var found = db.sql(select + "google_sub = ?").param(sub).query(Existing.class).optional();
        if (found.isEmpty()) {
            found = db.sql(select + "lower(email) = ?").param(email).query(Existing.class).optional();
            if (found.isPresent()) {
                boolean authoritative = email.endsWith("@gmail.com") || token.getClaimAsString("hd") != null;
                if (!authoritative || found.get().linked()) {
                    throw new ApiException(HttpStatus.CONFLICT, "Sign in to this account with its password");
                }
                if (!found.get().verified()) {
                    db.sql("update users set password_hash = ? where id = ?").params(passwords.encode(Tokens.random()), found.get().id()).update();
                    db.sql("update refresh_tokens set revoked = true where user_id = ?").param(found.get().id()).update();
                    db.sql("delete from push_tokens where user_id = ?").param(found.get().id()).update();
                }
                db.sql("update users set google_sub = ?, email_verified_at = coalesce(email_verified_at, now()) where id = ?")
                        .params(sub, found.get().id()).update();
            }
        }
        UUID id;
        if (found.isPresent()) {
            if (found.get().suspended()) throw new ApiException(HttpStatus.FORBIDDEN, "This account is suspended");
            UUID existing = found.get().id();
            if (mfa.enabled(existing) && !mfa.accepts(existing, code)) {
                throw ApiException.unauthorized("Enter the code from your authenticator app, or a recovery code");
            }
            id = found.get().id();
        } else {
            if (!adultConfirmed) throw ApiException.bad("Confirm that you are 18 or older to create an account");
            String name = token.getClaimAsString("name");
            if (name == null || name.isBlank()) name = email.substring(0, email.indexOf('@'));
            id = db.sql("insert into users(email, password_hash, display_name, adult_confirmed_at, google_sub, email_verified_at) "
                    + "values (?,?,?, now(), ?, now()) returning id")
                    .params(email, passwords.encode(Tokens.random()), name.length() > 80 ? name.substring(0, 80) : name, sub)
                    .query(UUID.class).single();
            db.sql("insert into profiles(user_id) values (?)").param(id).update();
            db.sql("insert into notification_preferences(user_id) values (?)").param(id).update();
            audit.log(id, "REGISTER_GOOGLE", null);
        }
        audit.log(id, "LOGIN_GOOGLE", null);
        return issue(id, UUID.randomUUID());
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
        var claims = JwtClaimsSet.builder().claim("sid", familyId.toString()).subject(userId.toString()).issuedAt(now)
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
