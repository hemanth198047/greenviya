package com.greenviya.ai;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** An OpenAI-compatible embeddings service. Off until AI_EMBEDDING_MODEL is set. */
@Component
public class Embeddings {
    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public Embeddings(@Value("${AI_EMBEDDING_BASE_URL:https://api.openai.com}") String baseUrl,
            @Value("${AI_EMBEDDING_API_KEY:}") String apiKey, @Value("${AI_EMBEDDING_MODEL:}") String model) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model.trim();
    }

    public boolean configured() { return !model.isEmpty(); }
    public String model() { return model; }

    /** The vector as pgvector's text form, e.g. [0.1,0.2]. */
    public String embed(String text) {
        var call = RestClient.create().post().uri(baseUrl + "/v1/embeddings").contentType(MediaType.APPLICATION_JSON);
        if (!apiKey.isBlank()) call = call.header("Authorization", "Bearer " + apiKey);
        JsonNode res = call.body(Map.of("model", model, "input", text)).retrieve().body(JsonNode.class);
        JsonNode vector = res == null ? null : res.path("data").path(0).path("embedding");
        if (vector == null || !vector.isArray() || vector.isEmpty()) throw new IllegalStateException("No embedding returned");
        var out = new StringBuilder("[");
        for (JsonNode n : vector) out.append(out.length() > 1 ? "," : "").append(n.asDouble());
        return out.append(']').toString();
    }
}
