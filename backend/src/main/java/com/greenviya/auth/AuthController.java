package com.greenviya.auth;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Web clients receive the refresh token as an HttpOnly cookie. Native clients send
 * "X-Client: mobile", receive it in the body and keep it in secure device storage.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    record Register(@NotBlank @Email @Size(max = 254) String email,
                    @NotBlank @Size(min = 10, max = 72) String password,
                    @NotBlank @Size(max = 80) String displayName,
                    @NotNull(message = "is required: you must be 18 or older") @AssertTrue(message = "is required: you must be 18 or older") Boolean adultConfirmed) {}
    record Login(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 72) String password,
                 @Size(max = 20) String code) {}
    record Refresh(String refreshToken) {}
    record Google(@NotBlank @Size(max = 4000) String credential, boolean adultConfirmed, @Size(max = 20) String code) {}

    private static final String COOKIE = "gv_refresh";
    private final AuthService auth;
    private final AppProperties props;

    public AuthController(AuthService auth, AppProperties props) {
        this.auth = auth;
        this.props = props;
    }

    @PostMapping("/register")
    ResponseEntity<Map<String, Object>> register(@Valid @RequestBody Register r,
            @RequestHeader(value = "X-Client", required = false) String client) {
        return respond(auth.register(r.email(), r.password(), r.displayName()), client);
    }

    @PostMapping("/login")
    ResponseEntity<Map<String, Object>> login(@Valid @RequestBody Login r,
            @RequestHeader(value = "X-Client", required = false) String client) {
        return respond(auth.login(r.email(), r.password(), r.code()), client);
    }

    @PostMapping("/google")
    ResponseEntity<Map<String, Object>> google(@Valid @RequestBody Google r,
            @RequestHeader(value = "X-Client", required = false) String client) {
        return respond(auth.google(r.credential(), r.adultConfirmed(), r.code()), client);
    }

    @PostMapping("/refresh")
    ResponseEntity<Map<String, Object>> refresh(@CookieValue(value = COOKIE, required = false) String cookie,
            @RequestBody(required = false) Refresh body,
            @RequestHeader(value = "X-Client", required = false) String client) {
        String token = pick(cookie, body);
        if (token == null) throw ApiException.unauthorized("Not signed in");
        return respond(auth.refresh(token), client);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(value = COOKIE, required = false) String cookie,
            @RequestBody(required = false) Refresh body) {
        String token = pick(cookie, body);
        if (token != null) auth.logout(token);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    private static String pick(String cookie, Refresh body) {
        if (body != null && body.refreshToken() != null) return body.refreshToken();
        return cookie == null || cookie.isBlank() ? null : cookie;
    }

    private ResponseEntity<Map<String, Object>> respond(AuthService.Session s, String client) {
        Map<String, Object> out = new HashMap<>();
        out.put("accessToken", s.accessToken());
        if ("mobile".equals(client)) {
            out.put("refreshToken", s.refreshToken());
            return ResponseEntity.ok(out);
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        cookie(s.refreshToken(), Duration.ofDays(props.security().refreshTokenDays())))
                .body(out);
    }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(props.security().secureCookies())
                .sameSite("Strict").path("/api/v1/auth").maxAge(age).build().toString();
    }
}
