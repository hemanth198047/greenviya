package com.greenviya.weather;

import com.greenviya.common.AppProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** Free endpoint is for non-commercial use; commercial use needs a paid key and customer endpoint. */
@Component
public class OpenMeteoProvider implements WeatherProvider {
    private final AppProperties.Weather config;

    public OpenMeteoProvider(AppProperties props) { this.config = props.weather(); }

    @Override public String id() { return "open-meteo"; }
    @Override public String attribution() { return "Weather data by Open-Meteo.com (CC BY 4.0)"; }

    @Override
    public Forecast fetch(double latitude, double longitude) {
        String url = config.baseUrl() + "/v1/forecast?latitude={lat}&longitude={lon}"
                + "&current=temperature_2m,relative_humidity_2m,wind_speed_10m"
                + "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max"
                + "&timezone=auto&forecast_days=7";
        if (config.apiKey() != null && !config.apiKey().isBlank()) url += "&apikey=" + config.apiKey();
        JsonNode root = RestClient.create().get().uri(url, latitude, longitude).retrieve().body(JsonNode.class);
        if (root == null) throw new IllegalStateException("Empty weather response");
        JsonNode current = root.path("current");
        JsonNode daily = root.path("daily");
        List<Forecast.Day> days = new ArrayList<>();
        for (int i = 0; i < daily.path("time").size(); i++) {
            days.add(new Forecast.Day(daily.path("time").path(i).asString(),
                    number(daily.path("temperature_2m_max").path(i)),
                    number(daily.path("temperature_2m_min").path(i)),
                    number(daily.path("precipitation_sum").path(i)),
                    number(daily.path("precipitation_probability_max").path(i)),
                    number(daily.path("wind_speed_10m_max").path(i))));
        }
        return new Forecast(number(current.path("temperature_2m")), number(current.path("relative_humidity_2m")),
                number(current.path("wind_speed_10m")), days);
    }

    private static Double number(JsonNode n) { return n.isNumber() ? n.asDouble() : null; }
}
