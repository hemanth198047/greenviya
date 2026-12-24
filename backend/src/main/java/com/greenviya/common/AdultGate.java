package com.greenviya.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Enforces {@link AdultOnly}. This is a self-declaration, not age verification. */
@Configuration
public class AdultGate implements WebMvcConfigurer, HandlerInterceptor {
    private final JdbcClient db;

    public AdultGate(JdbcClient db) { this.db = db; }

    @Override
    public void addInterceptors(InterceptorRegistry registry) { registry.addInterceptor(this); }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)
                || !(method.hasMethodAnnotation(AdultOnly.class)
                     || method.getBeanType().isAnnotationPresent(AdultOnly.class))) return true;
        Principal user = request.getUserPrincipal();
        boolean confirmed = user != null && db.sql("select adult_confirmed_at is not null from users where id = ?")
                .param(UUID.fromString(user.getName())).query(Boolean.class).optional().orElse(false);
        if (!confirmed) throw new ApiException(HttpStatus.FORBIDDEN, "Confirm that you are 18 or older to use this");
        return true;
    }
}
