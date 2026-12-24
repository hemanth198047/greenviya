package com.greenviya.recommend;

import com.greenviya.common.Current;
import com.greenviya.common.UserClock;
import com.greenviya.species.SpeciesController.Species;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** "What should I grow?" Rule-based, and every suggestion says why. */
@RestController
public class RecommendationController {
    public record Recommendation(Species species, List<String> reasons, List<String> cautions, String resources,
            String calendar) {}
    private record Context(String spaceType, String sunlight, String experience, String waterAvailability,
            boolean hasPets, boolean hasChildren) {}
    private record Scored(Recommendation rec, int score) {}

    private final JdbcClient db;
    private final UserClock clock;

    public RecommendationController(JdbcClient db, UserClock clock) {
        this.db = db;
        this.clock = clock;
    }

    /** goal: ANY, FOOD, POLLINATORS or LOW_MAINTENANCE */
    @GetMapping("/api/v1/recommendations")
    List<Recommendation> recommend(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String sunlight, @RequestParam(defaultValue = "ANY") String goal,
            @RequestParam(defaultValue = "false") boolean fragrant, @RequestParam(defaultValue = "false") boolean privacy,
            @RequestParam(defaultValue = "false") boolean shade, @RequestParam(required = false) String nativeTo) {
        UUID me = Current.id(jwt);
        Context c = db.sql("select space_type, sunlight, experience, water_availability, has_pets, has_children "
                + "from profiles where user_id = ?").param(me).query(Context.class).single();
        String light = sunlight != null ? sunlight : c.sunlight() != null ? c.sunlight() : "PARTIAL";
        int month = clock.today(me).getMonthValue();
        boolean indoor = "INDOOR".equals(c.spaceType());
        boolean smallSpace = indoor || "BALCONY".equals(c.spaceType()) || c.spaceType() == null;
        boolean novice = c.experience() == null || "NONE".equals(c.experience()) || "BEGINNER".equals(c.experience());

        record Space(String climate, String existingPlants) {}
        Space space = db.sql("select climate, coalesce(existing_plants, '') as existing_plants from profiles where user_id = ?")
                .param(me).query(Space.class).single();
        List<Scored> out = new ArrayList<>();
        for (Species s : db.sql("select * from species").query(Species.class).list()) {
            if (level(s.sunlight()) > level(light)) continue;
            if (fragrant && !s.fragrant()) continue;
            if (privacy && !s.privacyScreen()) continue;
            if (shade && "FULL".equals(s.sunlight())) continue;
            if (nativeTo != null && !nativeTo.isBlank()
                    && !s.nativeRange().toLowerCase().contains(nativeTo.trim().toLowerCase())) continue;
            if (c.hasPets() && Boolean.TRUE.equals(s.toxicToPets())) continue;
            if (c.hasChildren() && Boolean.TRUE.equals(s.toxicToHumans())) continue;
            if (smallSpace && "TREE".equals(s.category())) continue;
            if (indoor && !List.of("INDOOR", "SUCCULENT", "HERB").contains(s.category())) continue;
            if ("FOOD".equals(goal) && !s.edible()) continue;
            if ("POLLINATORS".equals(goal) && !s.pollinatorFriendly()) continue;

            List<String> reasons = new ArrayList<>();
            List<String> cautions = new ArrayList<>();
            int score = 0;
            reasons.add("Grows in the light you have");
            if (s.sunlight().equals(light)) score += 2;
            if ("EASY".equals(s.difficulty())) {
                reasons.add("Easy to grow");
                score += novice ? 3 : 1;
            } else if (novice) {
                cautions.add("Needs some experience");
                score -= 2;
            }
            if (Arrays.asList(s.sowMonths().split(",")).contains(String.valueOf(month))) {
                reasons.add("This month is a planting window (peninsular India)");
                score += 3;
            }
            if ("SCARCE".equals(c.waterAvailability()) && s.waterIntervalDays() >= 5) {
                reasons.add("Needs water only every " + s.waterIntervalDays() + " days or so");
                score += 3;
            }
            if ("LOW_MAINTENANCE".equals(goal)) score += Math.min(s.waterIntervalDays(), 10);
            if ("DRY".equals(space.climate()) && s.waterIntervalDays() >= 5) {
                reasons.add("Copes with dry spells");
                score += 2;
            }
            if ("TROPICAL".equals(space.climate()) && s.maxTempC() != null && s.maxTempC() < 32) {
                cautions.add("May struggle in tropical heat");
                score -= 2;
            }
            if ("HIGHLAND".equals(space.climate()) || "CONTINENTAL".equals(space.climate())) {
                if (s.minTempC() != null && s.minTempC() > 8) {
                    cautions.add("Needs protection from cold nights");
                    score -= 2;
                }
            }
            if (space.existingPlants().toLowerCase().contains(s.commonName().toLowerCase())) {
                cautions.add("You said you already have this");
                score -= 4;
            }
            if (s.pollinatorFriendly()) reasons.add("Supports pollinators");
            if (s.edible()) reasons.add("Gives you food");
            if ((c.hasPets() && s.toxicToPets() == null) || (c.hasChildren() && s.toxicToHumans() == null)) {
                cautions.add("Toxicity has not been assessed; verify before buying");
            }
            if (s.minPotLitres() != null) reasons.add("Use a pot of at least " + Math.round(s.minPotLitres()) + " L");
            out.add(new Scored(new Recommendation(s, reasons, cautions, resources(s),
                    calendar(s.sowMonths())), score));
        }
        out.sort(Comparator.comparingInt(Scored::score).reversed());
        return out.stream().limit(12).map(Scored::rec).toList();
    }

    /** Estimated from the base watering interval and smallest pot; real use depends on weather. */
    private static String resources(Species s) {
        if (s.minPotLitres() == null) return "Water about every " + s.waterIntervalDays() + " days.";
        double weekly = s.minPotLitres() * 0.2 * 7 / s.waterIntervalDays();
        return "Pot of " + Math.round(s.minPotLitres()) + " L or more, roughly "
                + Math.max(1, Math.round(weekly)) + " L of water a week (estimate).";
    }

    private static String calendar(String sowMonths) {
        List<String> names = new ArrayList<>();
        for (String m : sowMonths.split(",")) {
            if (!m.isBlank()) {
                names.add(java.time.Month.of(Integer.parseInt(m.trim()))
                        .getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH));
            }
        }
        return names.isEmpty() ? "" : "Sow or plant: " + String.join(", ", names) + " (peninsular India)";
    }

    private static int level(String light) {
        return "LOW".equals(light) ? 0 : "PARTIAL".equals(light) ? 1 : 2;
    }
}
