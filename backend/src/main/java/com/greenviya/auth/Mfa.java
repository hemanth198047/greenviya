package com.greenviya.auth;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Two-step sign-in. The shared secret is stored encrypted; recovery codes are stored hashed and work once. */
@Component
public class Mfa {
    private final JdbcClient db;
    private final SecretKeySpec key;
    private final LoginThrottle throttle;

    public Mfa(JdbcClient db, AppProperties props, LoginThrottle throttle, @Value("${MFA_KEY:}") String mfaKey) {
        this.db = db;
        this.throttle = throttle;
        // Changing whichever secret is used here turns existing enrolments unreadable.
        String source = mfaKey.isBlank() ? "mfa:" + props.security().jwtSecret() : mfaKey;
        try {
            this.key = new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8)), "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public boolean enabled(UUID user) {
        return db.sql("select mfa_enabled from users where id = ?").param(user).query(Boolean.class).optional().orElse(false);
    }

    /** Starts enrolment. Nothing is required at sign-in until a code has been confirmed. */
    public String begin(UUID user) {
        if (enabled(user)) throw ApiException.bad("Two-step sign-in is already on");
        String secret = Totp.newSecret();
        db.sql("update users set mfa_secret = ?, mfa_last_step = null where id = ?").params(seal(secret), user).update();
        return secret;
    }

    @Transactional
    public List<String> confirm(UUID user, String code) {
        if (enabled(user) || !guarded(user, () -> totp(user, code))) throw ApiException.bad("That code is not right");
        db.sql("update users set mfa_enabled = true where id = ?").param(user).update();
        var random = new SecureRandom();
        var codes = new ArrayList<String>();
        db.sql("delete from mfa_recovery_codes where user_id = ?").param(user).update();
        for (int i = 0; i < 8; i++) {
            byte[] b = new byte[7];
            random.nextBytes(b);
            String recovery = Totp.base32(b).substring(0, 10);
            codes.add(recovery);
            db.sql("insert into mfa_recovery_codes(user_id, code_hash) values (?,?)").params(user, Tokens.sha256(recovery)).update();
        }
        return codes;
    }

    public void disable(UUID user, String code) {
        if (!guarded(user, () -> accepts(user, code))) throw ApiException.bad("That code is not right");
        db.sql("update users set mfa_enabled = false, mfa_secret = null where id = ?").param(user).update();
        db.sql("delete from mfa_recovery_codes where user_id = ?").param(user).update();
    }

    /** Six digits can be guessed, so wrong answers are counted here as they are at sign-in. */
    private boolean guarded(UUID user, java.util.function.BooleanSupplier check) {
        String who = "mfa:" + user;
        throttle.check(who);
        boolean right = check.getAsBoolean();
        if (right) throttle.succeeded(who); else throttle.failed(who);
        return right;
    }

    /** An authenticator code that has not been used before, or an unused recovery code. */
    public boolean accepts(UUID user, String code) {
        if (code == null) return false;
        String c = code.replace(" ", "").toUpperCase(Locale.ROOT);
        if (c.length() == 6) return totp(user, c);
        return db.sql("delete from mfa_recovery_codes where user_id = ? and code_hash = ?").params(user, Tokens.sha256(c)).update() == 1;
    }

    private boolean totp(UUID user, String code) {
        String sealed = db.sql("select mfa_secret from users where id = ?").param(user).query(String.class).optional().orElse(null);
        if (sealed == null || code == null || !code.matches("\\d{6}")) return false;
        Long step = Totp.matching(open(sealed), code, Instant.now().getEpochSecond());
        return step != null && db.sql("update users set mfa_last_step = ? where id = ? and coalesce(mfa_last_step, 0) < ?")
                .params(step, user, step).update() == 1;
    }

    private String seal(String text) {
        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        byte[] out = run(Cipher.ENCRYPT_MODE, iv, text.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(iv) + "." + Base64.getEncoder().encodeToString(out);
    }

    private String open(String sealed) {
        String[] parts = sealed.split("\\.");
        return new String(run(Cipher.DECRYPT_MODE, Base64.getDecoder().decode(parts[0]), Base64.getDecoder().decode(parts[1])),
                StandardCharsets.UTF_8);
    }

    private byte[] run(int mode, byte[] iv, byte[] in) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
            return cipher.doFinal(in);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Two-step secret could not be read", e);
        }
    }
}
