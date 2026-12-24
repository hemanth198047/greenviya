package com.greenviya.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(String productName, String tagline, Security security, String corsOrigins, Weather weather,
                            Ai ai, String storageDir,
                            Payments payments, String adminUserIds, Push push,
                            Email email, String googleClientId, long plusPriceMinor) {
    public record Email(String provider, String host, int port, String username, String password, String from,
                        boolean tls, String webUrl) {}
    public record Push(String provider, String baseUrl) {}
    public record Payments(String provider, String baseUrl, String keyId, String keySecret, String webhookSecret) {}
    public record Security(String jwtSecret, int accessTokenMinutes, int refreshTokenDays,
                           boolean secureCookies, int authRequestsPerMinute) {}
    public record Weather(String provider, String baseUrl, String apiKey, int cacheMinutes) {}
    public record Ai(String provider, String baseUrl, String apiKey, String model, int dailyLimit) {}
}
