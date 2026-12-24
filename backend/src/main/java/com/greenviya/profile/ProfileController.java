package com.greenviya.profile;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class ProfileController {
    public record Profile(String email, String displayName, String personas, String language, String timeZone,
            String units, String currency, String locationName, Double latitude, Double longitude,
            String experience, String spaceType, Double spaceAreaSqm, String sunlight, String soilType,
            String waterAvailability, Double budget, Integer minutesPerWeek, String interests, String goals,
            boolean hasChildren, boolean hasPets, boolean onboarded) {}

    record Update(@NotNull @Size(max = 300) String personas, @NotNull @Size(max = 10) String language,
            @NotNull @Size(max = 60) String timeZone, @NotNull @Pattern(regexp = "METRIC|IMPERIAL") String units,
            @NotNull @Size(min = 3, max = 3) String currency, @Size(max = 120) String locationName,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Pattern(regexp = "NONE|BEGINNER|INTERMEDIATE|EXPERT") String experience,
            @Pattern(regexp = "INDOOR|BALCONY|TERRACE|OUTDOOR") String spaceType,
            @Min(0) Double spaceAreaSqm, @Pattern(regexp = "LOW|PARTIAL|FULL") String sunlight,
            @Size(max = 60) String soilType, @Pattern(regexp = "SCARCE|MODERATE|ABUNDANT") String waterAvailability,
            @Min(0) Double budget, @Min(0) Integer minutesPerWeek, @NotNull @Size(max = 500) String interests,
            @NotNull @Size(max = 500) String goals, boolean hasChildren, boolean hasPets) {}

    private final JdbcClient db;

    private final com.greenviya.common.Admins admins;

    public ProfileController(JdbcClient db, com.greenviya.common.Admins admins) {
        this.db = db;
        this.admins = admins;
    }

    @GetMapping
    Profile get(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select u.email, u.display_name, p.* from users u join profiles p on p.user_id = u.id where u.id = ?")
                .param(Current.id(jwt)).query(Profile.class).optional()
                .orElseThrow(() -> ApiException.notFound("Profile"));
    }

    @GetMapping("/id")
    Map<String, Object> id(@AuthenticationPrincipal Jwt jwt) {
        boolean adult = db.sql("select adult_confirmed_at is not null from users where id = ?")
                .param(Current.id(jwt)).query(Boolean.class).single();
        boolean expert = db.sql("select coalesce(expert_field, '') <> '' from users where id = ?")
                .param(Current.id(jwt)).query(Boolean.class).single();
        return Map.of("id", Current.id(jwt), "adultConfirmed", adult, "admin", admins.is(Current.id(jwt)), "expert", expert);
    }

    record AdultConfirmation(@NotNull @jakarta.validation.constraints.AssertTrue Boolean adultConfirmed) {}

    /** For accounts created before sign-up asked for this. */
    @org.springframework.web.bind.annotation.PostMapping("/confirm-adult")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    void confirmAdult(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AdultConfirmation in) {
        db.sql("update users set adult_confirmed_at = coalesce(adult_confirmed_at, now()) where id = ?")
                .param(Current.id(jwt)).update();
    }

    /** Saving the profile also completes onboarding. */
    @PutMapping
    Profile update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Update u) {
        if (!ZoneId.getAvailableZoneIds().contains(u.timeZone())) throw ApiException.bad("Unknown time zone");
        db.sql("""
                update profiles set personas=?, language=?, time_zone=?, units=?, currency=?, location_name=?,
                  latitude=?, longitude=?, experience=?, space_type=?, space_area_sqm=?, sunlight=?, soil_type=?,
                  water_availability=?, budget=?, minutes_per_week=?, interests=?, goals=?, has_children=?,
                  has_pets=?, onboarded=true where user_id=?""")
                .params(u.personas(), u.language(), u.timeZone(), u.units(), u.currency(), u.locationName(),
                        u.latitude(), u.longitude(), u.experience(), u.spaceType(), u.spaceAreaSqm(), u.sunlight(),
                        u.soilType(), u.waterAvailability(), u.budget(), u.minutesPerWeek(), u.interests(), u.goals(),
                        u.hasChildren(), u.hasPets(), Current.id(jwt))
                .update();
        return get(jwt);
    }

    /** Rule-based first steps derived from onboarding answers. */
    @GetMapping("/starting-plan")
    Map<String, Object> startingPlan(@AuthenticationPrincipal Jwt jwt) {
        Profile p = get(jwt);
        List<String> steps = new ArrayList<>();
        String space = p.spaceType() == null ? "BALCONY" : p.spaceType();
        steps.add("Create your first " + space.toLowerCase() + " garden and record how much sun it gets.");
        if ("LOW".equals(p.sunlight()) || "INDOOR".equals(space)) {
            steps.add("Start with low-light foliage plants such as snake plant or pothos.");
        } else if ("FULL".equals(p.sunlight())) {
            steps.add("Full sun suits tomato, chilli, basil and marigold.");
        } else {
            steps.add("Partial sun suits mint, coriander, spinach and many flowering plants.");
        }
        if (p.hasPets() || p.hasChildren()) {
            steps.add("Check the toxicity note on each plant before buying; you have children or pets at home.");
        }
        if ("SCARCE".equals(p.waterAvailability())) {
            steps.add("Mulch containers and choose plants with long watering intervals.");
        }
        if (p.budget() != null && p.budget() > 0) {
            steps.add("Plan within " + p.currency() + " " + Math.round(p.budget())
                    + ": containers and potting mix first, then two or three plants.");
        }
        if ("NONE".equals(p.experience()) || "BEGINNER".equals(p.experience()) || p.experience() == null) {
            steps.add("Grow two or three easy plants for a month before expanding.");
        }
        return Map.of("steps", steps);
    }

    record AnalyticsConsent(boolean granted) {}

    @GetMapping("/analytics-consent")
    Map<String, Boolean> analytics(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("granted", db.sql("select analytics_consent from profiles where user_id = ?").param(Current.id(jwt))
                .query(Boolean.class).single());
    }

    @org.springframework.web.bind.annotation.PutMapping("/analytics-consent")
    Map<String, Boolean> analytics(@AuthenticationPrincipal Jwt jwt, @org.springframework.web.bind.annotation.RequestBody AnalyticsConsent c) {
        db.sql("update profiles set analytics_consent = ? where user_id = ?").params(c.granted(), Current.id(jwt)).update();
        return analytics(jwt);
    }
}
