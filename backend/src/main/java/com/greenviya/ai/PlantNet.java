package com.greenviya.ai;

import com.greenviya.common.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Pl@ntNet identification, used instead of the language model when PLANTNET_API_KEY is set. Not verified live. */
@Component
public class PlantNet {
    public record Match(String commonName, String scientificName, int confidencePercent) {}

    private final String key;

    public PlantNet(@Value("${PLANTNET_API_KEY:}") String key) { this.key = key.trim(); }

    public boolean configured() { return !key.isEmpty(); }

    public List<Match> identify(List<byte[]> jpegs) {
        var form = new LinkedMultiValueMap<String, Object>();
        for (byte[] jpeg : jpegs) {
            form.add("images", new ByteArrayResource(jpeg) {
                @Override
                public String getFilename() { return "photo.jpg"; }
            });
            form.add("organs", "auto");
        }
        JsonNode res;
        try {
            res = RestClient.create().post().uri("https://my-api.plantnet.org/v2/identify/all?api-key={key}", key)
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(form).retrieve().body(JsonNode.class);
        } catch (RuntimeException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The identification service did not respond. Try again later.");
        }
        var out = new ArrayList<Match>();
        if (res != null) {
            for (JsonNode r : res.path("results")) {
                String scientific = r.path("species").path("scientificNameWithoutAuthor").asString("");
                if (scientific.isEmpty() || out.size() == 3) continue;
                out.add(new Match(r.path("species").path("commonNames").path(0).asString(scientific), scientific,
                        Math.max(0, Math.min(99, (int) Math.round(r.path("score").asDouble(0) * 100)))));
            }
        }
        return out;
    }
}
