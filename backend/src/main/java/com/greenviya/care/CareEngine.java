package com.greenviya.care;

import com.greenviya.weather.Forecast;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Pure interval calculation so every adjustment can be explained to the gardener. */
public final class CareEngine {
    public record Conditions(Double containerLitres, String sunlight, boolean outdoors, Forecast forecast,
            String soilType, String growthStage) {
        public Conditions(Double containerLitres, String sunlight, boolean outdoors, Forecast forecast) {
            this(containerLitres, sunlight, outdoors, forecast, null, null);
        }
    }
    public record Result(int days, String reason) {}

    private CareEngine() {}

    public static Result interval(String careType, int baseDays, double adaptiveFactor, Conditions c) {
        double days = baseDays * adaptiveFactor;
        List<String> reasons = new ArrayList<>();
        reasons.add("base " + baseDays + " days");
        if ("WATER".equals(careType)) {
            if (c.containerLitres() != null && c.containerLitres() < 5) {
                days *= 0.75;
                reasons.add("small container dries faster");
            } else if (c.containerLitres() != null && c.containerLitres() > 30) {
                days *= 1.25;
                reasons.add("large container holds moisture");
            }
            if ("FULL".equals(c.sunlight())) {
                days *= 0.85;
                reasons.add("full sun");
            } else if ("LOW".equals(c.sunlight())) {
                days *= 1.2;
                reasons.add("low light");
            }
            if (c.outdoors() && c.forecast() != null) {
                double hottest = c.forecast().days().stream().limit(3).filter(d -> d.maxC() != null)
                        .mapToDouble(Forecast.Day::maxC).average().orElse(Double.NaN);
                if (hottest >= 35) {
                    days *= 0.7;
                    reasons.add("hot forecast");
                } else if (hottest >= 30) {
                    days *= 0.85;
                    reasons.add("warm forecast");
                } else if (hottest <= 18) {
                    days *= 1.3;
                    reasons.add("cool forecast");
                }
                if (c.forecast().humidity() != null && c.forecast().humidity() >= 80) {
                    days *= 1.15;
                    reasons.add("humid air");
                }
            }
            if ("SANDY".equals(c.soilType())) {
                days *= 0.8;
                reasons.add("sandy soil drains fast");
            } else if ("CLAY".equals(c.soilType())) {
                days *= 1.2;
                reasons.add("clay holds water");
            }
            if ("SEEDLING".equals(c.growthStage())) {
                days *= 0.7;
                reasons.add("seedling roots are shallow");
            } else if ("DORMANT".equals(c.growthStage())) {
                days *= 1.6;
                reasons.add("resting plant");
            }
            if (adaptiveFactor > 1.01) reasons.add("you found the soil still wet");
            if (adaptiveFactor < 0.99) reasons.add("you found the soil very dry");
        }
        if ("FERTILIZE".equals(careType) && "DORMANT".equals(c.growthStage())) {
            days *= 2;
            reasons.add("resting plant");
        }
        return new Result((int) Math.max(1, Math.round(days)), String.join(", ", reasons));
    }

    /** Rain advice never moves the date silently; the gardener decides after checking the soil. */
    public static String rainAdvice(boolean outdoors, Forecast f, LocalDate due, LocalDate today) {
        if (!outdoors || f == null || due.isAfter(today)) return null;
        double mm = f.days().stream().limit(2).filter(d -> d.rainMm() != null)
                .mapToDouble(Forecast.Day::rainMm).sum();
        return mm >= 5 ? "About " + Math.round(mm) + " mm of rain is forecast. Check the soil; you may be able to skip."
                : null;
    }
}
