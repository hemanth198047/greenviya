package com.greenviya.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.lang.annotation.Annotation;
import java.security.Principal;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Account-level checks for every signed-in request: suspension, {@link AdminOnly} and {@link AdultOnly}.
 * The age check is a self-declaration, not age verification.
 */
@Configuration
public class AccessGate implements WebMvcConfigurer, HandlerInterceptor {
    private record Flags(boolean adult, boolean suspended) {}

    private final JdbcClient db;
    private final Admins admins;

    private final boolean adminMfaRequired;
    private final boolean requireVerifiedEmail;

    public AccessGate(JdbcClient db, Admins admins,
            @org.springframework.beans.factory.annotation.Value("${ADMIN_MFA_REQUIRED:false}") boolean adminMfaRequired,
            @org.springframework.beans.factory.annotation.Value("${REQUIRE_VERIFIED_EMAIL:false}") boolean requireVerifiedEmail) {
        this.requireVerifiedEmail = requireVerifiedEmail;
        this.adminMfaRequired = adminMfaRequired;
        this.db = db;
        this.admins = admins;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) { registry.addInterceptor(this); }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) return true;
        Principal principal = request.getUserPrincipal();
        if (principal == null) return true; // public endpoints; everything else was rejected by security
        UUID user = UUID.fromString(principal.getName());
        Flags flags = db.sql("select adult_confirmed_at is not null as adult, suspended_at is not null as suspended "
                + "from users where id = ?").param(user).query(Flags.class).optional()
                .orElseThrow(() -> ApiException.unauthorized("This account no longer exists"));
        // A suspended person can still export or delete their data.
        if (flags.suspended() && !request.getRequestURI().startsWith("/api/v1/account/")
                && !request.getRequestURI().equals("/api/v1/me/appeal")) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This account is suspended");
        }
        String feature = feature(request.getRequestURI());
        if (feature != null && db.sql("select exists(select 1 from feature_flags where key = ? and not enabled)")
                .param(feature).query(Boolean.class).single()) {
            throw ApiException.notFound("Page");
        }
        AdminOnly admin = method.getMethodAnnotation(AdminOnly.class) != null ? method.getMethodAnnotation(AdminOnly.class)
                : method.getBeanType().getAnnotation(AdminOnly.class);
        if (admin != null && !admins.is(user) && (admin.value().isEmpty() || !db.sql(
                "select exists(select 1 from staff_roles where user_id = ? and role = ?)").params(user, admin.value())
                .query(Boolean.class).single())) throw ApiException.notFound("Page");
        if (admin != null && adminMfaRequired && !db.sql("select mfa_enabled from users where id = ?").param(user)
                .query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Turn on two-step sign-in in Settings to use this");
        }
        // With REQUIRE_VERIFIED_EMAIL, anything other people will see or buy needs a proven address.
        if (requireVerifiedEmail && !"GET".equals(request.getMethod())
                && request.getRequestURI().matches("/api/v1/(groups|posts|messages|market|places|observations|projects)(/.*)?")
                && !db.sql("select email_verified_at is not null from users where id = ?").param(user).query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Confirm your email address to use this");
        }
        if (has(method, AdultOnly.class) && !flags.adult()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Confirm that you are 18 or older to use this");
        }
        return true;
    }

    /** Which switchable feature a path belongs to. Payment webhooks are never switched off. */
    static String feature(String uri) {
        String[] parts = uri.split("/");
        if (parts.length < 4) return null;
        return switch (parts[3]) {
            case "groups", "feed", "posts" -> "community";
            case "market" -> "market";
            case "projects", "activities", "volunteering" -> "projects";
            case "organizations" -> "organizations";
            case "places" -> "places";
            case "observations" -> "biodiversity";
            case "kids" -> "kids";
            case "companion", "identifications", "agent", "specialists", "identify" -> "ai";
            default -> null;
        };
    }

    private static boolean has(HandlerMethod method, Class<? extends Annotation> annotation) {
        return method.hasMethodAnnotation(annotation) || method.getBeanType().isAnnotationPresent(annotation);
    }
}
