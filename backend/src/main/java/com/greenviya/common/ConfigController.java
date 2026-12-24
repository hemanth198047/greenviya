package com.greenviya.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConfigController {
    private final AppProperties props;
    private final com.greenviya.market.PaymentProvider payments;

    private final com.greenviya.auth.GoogleSignIn google;
    private final com.greenviya.mail.Mailer mailer;
    private final org.springframework.jdbc.core.simple.JdbcClient db;

    public ConfigController(AppProperties props, com.greenviya.market.PaymentProvider payments,
                            com.greenviya.auth.GoogleSignIn google, com.greenviya.mail.Mailer mailer,
                            org.springframework.jdbc.core.simple.JdbcClient db) {
        this.google = google;
        this.mailer = mailer;
        this.db = db;
        this.props = props;
        this.payments = payments;
    }

    @GetMapping("/api/v1/config/public")
    Map<String, Object> publicConfig() {
        return Map.of("productName", props.productName(), "tagline", props.tagline(),
                "paymentsEnabled", payments.configured(),
                "emailEnabled", mailer.configured(),
                "googleClientId", google.clientId(),
                "disabledFeatures", db.sql("select key from feature_flags where not enabled").query(String.class).list(),
                "weatherEnabled", !"none".equalsIgnoreCase(props.weather().provider()),
                "aiEnabled", !"none".equalsIgnoreCase(props.ai().provider()) && !props.ai().model().isBlank());
    }
}
