package com.greenviya.weather;

import com.greenviya.common.AppProperties;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class WeatherService {
    public record Alert(String type, String date, String message) {}
    /** status: OK, STALE, NOT_CONFIGURED, NO_LOCATION or UNAVAILABLE */
    public record Report(String status, Forecast forecast, List<Alert> alerts, String attribution,
                         OffsetDateTime fetchedAt) {
        static Report empty(String status) { return new Report(status, null, List.of(), null, null); }
    }
    private record Cached(String payload, OffsetDateTime fetchedAt) {}

    private static final Logger log = LoggerFactory.getLogger(WeatherService.class);

    private final JdbcClient db;
    private final JsonMapper json;
    private final AppProperties props;
    private final List<WeatherProvider> providers;

    public WeatherService(JdbcClient db, JsonMapper json, AppProperties props, List<WeatherProvider> providers) {
        this.db = db;
        this.json = json;
        this.props = props;
        this.providers = providers;
    }

    public Report report(Double latitude, Double longitude) {
        WeatherProvider provider = providers.stream()
                .filter(p -> p.id().equalsIgnoreCase(props.weather().provider())).findFirst().orElse(null);
        if (provider == null) return Report.empty("NOT_CONFIGURED");
        if (latitude == null || longitude == null) return Report.empty("NO_LOCATION");
        // Two decimals (about 1 km) is enough for a forecast and avoids sending a precise home location.
        double lat = Math.round(latitude * 100) / 100.0;
        double lon = Math.round(longitude * 100) / 100.0;
        String key = String.format(Locale.ROOT, "%s:%.2f:%.2f", provider.id(), lat, lon);
        var cached = db.sql("select payload, fetched_at from weather_cache where location_key = ?")
                .param(key).query(Cached.class).optional();
        if (cached.isPresent() && cached.get().fetchedAt()
                .isAfter(OffsetDateTime.now().minusMinutes(props.weather().cacheMinutes()))) {
            return build("OK", read(cached.get().payload()), provider, cached.get().fetchedAt());
        }
        try {
            Forecast f = provider.fetch(lat, lon);
            db.sql("insert into weather_cache(location_key, payload) values (?,?) on conflict (location_key) "
                    + "do update set payload = excluded.payload, fetched_at = now()")
                    .params(key, json.writeValueAsString(f)).update();
            return build("OK", f, provider, OffsetDateTime.now());
        } catch (RuntimeException e) {
            log.warn("Weather fetch failed: {}", e.getClass().getSimpleName());
            return cached.map(c -> build("STALE", read(c.payload()), provider, c.fetchedAt()))
                    .orElse(Report.empty("UNAVAILABLE"));
        }
    }

    private Forecast read(String payload) { return json.readValue(payload, Forecast.class); }

    private Report build(String status, Forecast f, WeatherProvider p, OffsetDateTime at) {
        List<Alert> alerts = warnings(f);
        return new Report(status, f, alerts, p.attribution(), at);
    }

    /** Warnings for the next three days, and a dry spell over the whole forecast. */
    static List<Alert> warnings(Forecast f) {
        List<Alert> alerts = new ArrayList<>();
        for (Forecast.Day d : f.days().stream().limit(3).toList()) {
            if (d.maxC() != null && d.maxC() >= 38) alerts.add(new Alert("HEAT", d.date(),
                    "Very hot day expected. Shade tender plants and check soil moisture in the evening."));
            if (d.minC() != null && d.minC() <= 2) alerts.add(new Alert("FROST", d.date(),
                    "Frost risk. Cover or move cold-sensitive plants."));
            if (d.rainMm() != null && d.rainMm() >= 30) alerts.add(new Alert("HEAVY_RAIN", d.date(),
                    "Heavy rain expected. Check drainage and move pots that can waterlog."));
            if (d.windMaxKmh() != null && d.windMaxKmh() >= 40) alerts.add(new Alert("WIND", d.date(),
                    "Strong wind. Secure tall plants and hanging containers."));
        }
        boolean windy = alerts.stream().anyMatch(a -> a.type().equals("WIND"));
        if (!windy && f.windKmh() != null && f.windKmh() >= 40) {
            alerts.add(new Alert("WIND", f.days().isEmpty() ? "" : f.days().get(0).date(),
                    "Strong wind. Secure tall plants and hanging containers."));
        }
        if (f.days().size() >= 7 && f.days().stream().allMatch(d -> d.rainMm() != null && d.rainMm() < 1
                && d.maxC() != null && d.maxC() >= 32)) {
            alerts.add(new Alert("DRY_SPELL", f.days().get(0).date(),
                    "A hot week with no real rain is forecast. Mulch, and plan your water."));
        }
        return alerts;
    }
}
