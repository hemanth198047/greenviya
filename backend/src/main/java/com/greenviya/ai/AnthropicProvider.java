package com.greenviya.ai;

import com.greenviya.common.AppProperties;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@Component
public class AnthropicProvider implements AiProvider {
    private final AppProperties.Ai config;

    public AnthropicProvider(AppProperties props) { this.config = props.ai(); }

    @Override public String id() { return "anthropic"; }

    @Override
    public Reply complete(Request r) {
        List<Map<String, Object>> messages = new ArrayList<>();
        for (int i = 0; i < r.turns().size(); i++) {
            Turn t = r.turns().get(i);
            List<Object> content = new ArrayList<>();
            if (r.jpeg() != null && i == r.turns().size() - 1) {
                content.add(Map.of("type", "image", "source", Map.of("type", "base64", "media_type", "image/jpeg",
                        "data", Base64.getEncoder().encodeToString(r.jpeg()))));
            }
            content.add(Map.of("type", "text", "text", t.text()));
            messages.add(Map.of("role", t.role(), "content", content));
        }
        String base = config.baseUrl().isBlank() ? "https://api.anthropic.com" : config.baseUrl();
        JsonNode res = RestClient.create().post().uri(base + "/v1/messages")
                .header("x-api-key", config.apiKey()).header("anthropic-version", "2023-06-01")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("model", config.model(), "max_tokens", 1500, "system", r.system(), "messages", messages))
                .retrieve().body(JsonNode.class);
        if (res == null) throw new IllegalStateException("Empty AI response");
        StringBuilder text = new StringBuilder();
        for (JsonNode block : res.path("content")) {
            if (block.path("text").isString()) text.append(block.path("text").asString());
        }
        return new Reply(text.toString(), count(res.path("usage").path("input_tokens")),
                count(res.path("usage").path("output_tokens")));
    }

    private static Integer count(JsonNode n) { return n.isNumber() ? n.asInt() : null; }
}
