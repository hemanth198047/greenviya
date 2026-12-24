package com.greenviya.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(String productName, String tagline, Security security, String corsOrigins, Weather weather,
                            Ai ai, String storageDir) {
    public record Security(String jwtSecret, int accessTokenMinutes, int refreshTokenDays,
                           boolean secureCookies, int authRequestsPerMinute) {}
    public record Weather(String provider, String baseUrl, String apiKey, int cacheMinutes) {}
    public record Ai(String provider, String baseUrl, String apiKey, String model, int dailyLimit) {}
}
