package com.greenviya.auth;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import com.greenviya.mail.Mailer;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Checks a Google ID token. Needs a client id and working email, because people who join with Google set a
 * password (needed to delete the account) through a reset email. Never run against Google from this code base.
 */
@Component
public class GoogleSignIn {
    private final String clientId;
    private final Mailer mailer;
    private JwtDecoder decoder;

    public GoogleSignIn(AppProperties props, Mailer mailer) {
        this.clientId = props.googleClientId() == null ? "" : props.googleClientId().trim();
        this.mailer = mailer;
    }

    public boolean configured() { return !clientId.isEmpty() && mailer.configured(); }

    public String clientId() { return configured() ? clientId : ""; }

    private synchronized JwtDecoder decoder() {
        if (decoder == null) {
            var d = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
            d.setJwtValidator(new DelegatingOAuth2TokenValidator<Jwt>(new JwtTimestampValidator(),
                    new JwtClaimValidator<Object>("iss", iss -> iss != null
                            && List.of("https://accounts.google.com", "accounts.google.com").contains(iss.toString())),
                    new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains(clientId))));
            decoder = d;
        }
        return decoder;
    }

    Jwt verify(String credential) {
        if (!configured()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not set up");
        try {
            Jwt token = decoder().decode(credential);
            if (!Boolean.parseBoolean(String.valueOf(token.getClaims().get("email_verified")))
                    || token.getClaimAsString("email") == null) {
                throw ApiException.unauthorized("Google has not verified this email address");
            }
            return token;
        } catch (JwtException e) {
            throw ApiException.unauthorized("Google sign-in failed");
        }
    }
}
