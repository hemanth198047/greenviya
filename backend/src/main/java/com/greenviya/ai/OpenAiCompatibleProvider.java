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

/** Works with OpenAI and compatible servers such as Ollama. Image input depends on the chosen model. */
@Component
public class OpenAiCompatibleProvider implements AiProvider {
    private final AppProperties.Ai config;

    public OpenAiCompatibleProvider(AppProperties props) { this.config = props.ai(); }

    @Override public String id() { return "openai"; }

    @Override
    public Reply complete(Request r) {
        List<Object> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", r.system()));
        for (int i = 0; i < r.turns().size(); i++) {
            Turn t = r.turns().get(i);
            Object content = t.text();
            if (r.jpeg() != null && i == r.turns().size() - 1) {
                content = List.of(Map.of("type", "text", "text", t.text()), Map.of("type", "image_url", "image_url",
                        Map.of("url", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(r.jpeg()))));
            }
            messages.add(Map.of("role", t.role(), "content", content));
        }
        String base = config.baseUrl().isBlank() ? "https://api.openai.com" : config.baseUrl();
        var call = RestClient.create().post().uri(base + "/v1/chat/completions").contentType(MediaType.APPLICATION_JSON);
        if (!config.apiKey().isBlank()) call = call.header("Authorization", "Bearer " + config.apiKey());
        JsonNode res = call.body(Map.of("model", config.model(), "messages", messages)).retrieve().body(JsonNode.class);
        if (res == null) throw new IllegalStateException("Empty AI response");
        JsonNode text = res.path("choices").path(0).path("message").path("content");
        if (!text.isString()) throw new IllegalStateException("AI response had no text");
        JsonNode usage = res.path("usage");
        return new Reply(text.asString(), usage.path("prompt_tokens").isNumber() ? usage.path("prompt_tokens").asInt() : null,
                usage.path("completion_tokens").isNumber() ? usage.path("completion_tokens").asInt() : null);
    }
}
