package com.greenviya.explore;

import com.greenviya.common.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Recent public sightings near a rounded position. Off unless configured, and never verified live.
 * Only names and dates are passed on, not where anything was seen.
 */
@RestController
public class CitizenScienceController {
    public record Sighting(String source, String commonName, String scientificName, String seenOn, String link) {}
    public record Report(List<String> configured, List<Sighting> sightings) {}

    private final boolean inaturalist;
    private final String ebirdKey;

    public CitizenScienceController(@Value("${INATURALIST_ENABLED:false}") boolean inaturalist,
            @Value("${EBIRD_API_KEY:}") String ebirdKey) {
        this.inaturalist = inaturalist;
        this.ebirdKey = ebirdKey.trim();
    }

    @GetMapping("/api/v1/citizen-science/nearby")
    Report nearby(@RequestParam double lat, @RequestParam double lon) {
        if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) throw ApiException.bad("Unknown position");
        double la = Math.round(lat * 10) / 10.0, lo = Math.round(lon * 10) / 10.0;
        var configured = new ArrayList<String>();
        var out = new ArrayList<Sighting>();
        if (inaturalist) {
            configured.add("iNaturalist");
            JsonNode res = get(RestClient.create().get().uri("https://api.inaturalist.org/v1/observations?lat={a}&lng={o}"
                    + "&radius=15&quality_grade=research&order_by=observed_on&per_page=20", la, lo));
            for (JsonNode r : res.path("results")) {
                String scientific = r.path("taxon").path("name").asString("");
                if (scientific.isEmpty()) continue;
                out.add(new Sighting("iNaturalist", r.path("taxon").path("preferred_common_name").asString(scientific),
                        scientific, r.path("observed_on").asString(""), "https://www.inaturalist.org/taxa/" + r.path("taxon").path("id").asLong(0)));
            }
        }
        if (!ebirdKey.isEmpty()) {
            configured.add("eBird");
            JsonNode res = get(RestClient.create().get().uri("https://api.ebird.org/v2/data/obs/geo/recent?lat={a}&lng={o}&dist=15&maxResults=20", la, lo)
                    .header("X-eBirdApiToken", ebirdKey));
            for (JsonNode r : res) {
                out.add(new Sighting("eBird", r.path("comName").asString(""), r.path("sciName").asString(""),
                        r.path("obsDt").asString(""), "https://ebird.org/species/" + r.path("speciesCode").asString("")));
            }
        }
        return new Report(configured, out);
    }

    private static JsonNode get(RestClient.RequestHeadersSpec<?> request) {
        try {
            JsonNode body = request.retrieve().body(JsonNode.class);
            if (body != null) return body;
        } catch (RuntimeException e) {
            // reported below
        }
        throw new ApiException(HttpStatus.BAD_GATEWAY, "A sightings service did not respond. Try again later.");
    }
}
