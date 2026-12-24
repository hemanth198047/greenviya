package com.greenviya.notification;

import com.greenviya.common.AppProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

/** Mobile push through Expo's push service. Off unless PUSH_PROVIDER=expo. Never run against the live service. */
@Component
public class PushSender {
    private static final Logger log = LoggerFactory.getLogger(PushSender.class);
    private final boolean enabled;
    private final JdbcClient db;
    private final ObjectMapper json;
    private final RestClient http;

    public PushSender(AppProperties props, JdbcClient db, ObjectMapper json) {
        this.enabled = "expo".equalsIgnoreCase(props.push().provider());
        this.db = db;
        this.json = json;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.http = RestClient.builder().requestFactory(factory).baseUrl(props.push().baseUrl()).build();
    }

    public boolean enabled() { return enabled; }

    /** Fire and forget: a push failure must never affect the request that caused it. */
    public void send(UUID userId, String title, String body) {
        if (!enabled) return;
        List<String> tokens = db.sql("select token from push_tokens where user_id = ? limit 100").param(userId)
                .query(String.class).list();
        if (tokens.isEmpty()) return;
        var messages = tokens.stream().map(t -> Map.of("to", t, "title", title, "body", body)).toList();
        CompletableFuture.runAsync(() -> {
            try {
                http.post().uri("/--/api/v2/push/send").contentType(MediaType.APPLICATION_JSON)
                        .body(json.writeValueAsBytes(messages)).retrieve().toBodilessEntity();
            } catch (RuntimeException e) {
                log.warn("Push delivery failed: {}", e.getClass().getSimpleName());
            }
        });
    }
}
