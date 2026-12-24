package com.greenviya.health;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Transparent symptom rules. It suggests possibilities to check; it does not diagnose. */
public final class Triage {
    public record Cause(String name, String confidence, List<String> checks, List<String> actions,
            String prevention) {}
    private record Rule(String name, Set<String> symptoms, String soil, List<String> checks, List<String> actions,
            String prevention) {}

    private static final List<Rule> RULES = List.of(
        new Rule("Overwatering or poor drainage", Set.of("YELLOW_LEAVES", "WILTING", "LEAF_DROP"), "WET",
            List.of("Is water draining from the pot?", "Do the lower leaves feel soft?"),
            List.of("Pause watering until the top few centimetres are dry", "Clear drainage holes"),
            "Water after checking the soil, not by calendar alone."),
        new Rule("Root rot", Set.of("ROOT_SMELL", "WILTING", "YELLOW_LEAVES"), "WET",
            List.of("Slide the plant out: are roots brown, mushy or foul smelling?"),
            List.of("Trim rotten roots with clean scissors", "Repot in fresh, free-draining mix"),
            "Use pots with drainage and avoid standing water."),
        new Rule("Underwatering", Set.of("WILTING", "BROWN_TIPS", "LEAF_DROP"), "DRY",
            List.of("Is the pot light when lifted?"),
            List.of("Water slowly until it drains", "Add mulch"),
            "Check soil more often in hot or windy weather."),
        new Rule("Nutrient deficiency", Set.of("YELLOW_LEAVES", "STUNTED"), null,
            List.of("Are old or new leaves affected first?", "When was it last fed or repotted?"),
            List.of("Add well-rotted compost", "Avoid overdosing fertilizer"),
            "Feed lightly during active growth."),
        new Rule("Sap-sucking pests (aphids, mealybugs, scale)", Set.of("STICKY_RESIDUE", "YELLOW_LEAVES", "STUNTED"), null,
            List.of("Check leaf undersides and stem joints"),
            List.of("Isolate the plant", "Wash pests off with water", "Use insecticidal soap or neem product as labelled"),
            "Inspect weekly and quarantine new plants."),
        new Rule("Chewing pests (caterpillars, snails, beetles)", Set.of("HOLES"), null,
            List.of("Look at night and under leaves"),
            List.of("Remove by hand", "Protect with netting"),
            "Encourage birds and predatory insects."),
        new Rule("Fungal leaf disease", Set.of("SPOTS", "WHITE_POWDER", "LEAF_DROP"), null,
            List.of("Are spots spreading? Is there white powder or rings?"),
            List.of("Remove affected leaves and discard them", "Water the soil, not the leaves", "Improve airflow"),
            "Space plants and water in the morning."),
        new Rule("Sun or heat stress", Set.of("SCORCHED_PATCHES", "BROWN_TIPS", "WILTING"), null,
            List.of("Was it recently moved into stronger sun?"),
            List.of("Give afternoon shade", "Do not cut all damaged leaves at once"),
            "Acclimatise plants to sun over a week."),
        new Rule("Not enough light", Set.of("LEGGY", "STUNTED"), null,
            List.of("How many hours of direct or bright light does it get?"),
            List.of("Move to a brighter spot gradually"),
            "Match the plant to the light available."));

    public static final Set<String> SYMPTOMS = Set.of("YELLOW_LEAVES", "BROWN_TIPS", "WILTING", "SPOTS",
            "WHITE_POWDER", "STICKY_RESIDUE", "HOLES", "LEGGY", "ROOT_SMELL", "LEAF_DROP", "SCORCHED_PATCHES", "STUNTED");

    private Triage() {}

    public static List<Cause> assess(Set<String> symptoms, String soil) {
        Map<Cause, Double> scored = new LinkedHashMap<>();
        for (Rule r : RULES) {
            long matched = r.symptoms().stream().filter(symptoms::contains).count();
            if (matched == 0) continue;
            double score = (double) matched / symptoms.size() + matched * 0.2;
            if (r.soil() != null && soil != null) score += r.soil().equals(soil) ? 0.5 : -0.6;
            if (score <= 0.3) continue;
            scored.put(new Cause(r.name(), score >= 1.3 ? "MODERATE" : "LOW", r.checks(), r.actions(), r.prevention()),
                    score);
        }
        return new ArrayList<>(scored.entrySet().stream()
                .sorted(Map.Entry.<Cause, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(4).map(Map.Entry::getKey).toList());
    }
}
