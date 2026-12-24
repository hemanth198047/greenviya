package com.greenviya.species;

import com.greenviya.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Checks a name against the GBIF backbone taxonomy. Off unless GREENVIYA_TAXONOMY_PROVIDER=gbif. */
@RestController
public class TaxonomyController {
    public record Match(String status, String scientificName, String rank, String family, Integer confidence,
            String attribution) {
        static Match empty(String status) { return new Match(status, null, null, null, null, null); }
    }

    private final String provider;
    private final String baseUrl;

    public TaxonomyController(@Value("${greenviya.taxonomy.provider:}") String provider,
            @Value("${greenviya.taxonomy.base-url:https://api.gbif.org}") String baseUrl) {
        this.provider = provider;
        this.baseUrl = baseUrl;
    }

    @GetMapping("/api/v1/taxonomy")
    Match match(@RequestParam String name) {
        if (name.isBlank() || name.length() > 120) throw ApiException.bad("Enter a name");
        if (!"gbif".equalsIgnoreCase(provider)) return Match.empty("NOT_CONFIGURED");
        try {
            JsonNode n = RestClient.create().get().uri(baseUrl + "/v1/species/match?name={name}", name.trim())
                    .retrieve().body(JsonNode.class);
            if (n == null || "NONE".equals(n.path("matchType").asString(""))) return Match.empty("NO_MATCH");
            return new Match("OK", n.path("scientificName").asString(""), n.path("rank").asString(""),
                    n.path("family").asString(""), n.path("confidence").asInt(0), "GBIF Backbone Taxonomy (gbif.org)");
        } catch (RuntimeException e) {
            return Match.empty("UNAVAILABLE");
        }
    }
}
