package com.greenviya.weather;

import java.util.List;

public record Forecast(Double temperatureC, Double humidity, Double windKmh, List<Day> days) {
    public record Day(String date, Double maxC, Double minC, Double rainMm, Double rainChance, Double windMaxKmh) {
        public Day(String date, Double maxC, Double minC, Double rainMm, Double rainChance) {
            this(date, maxC, minC, rainMm, rainChance, null);
        }
    }
}
