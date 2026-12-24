package com.greenviya.health;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.common.UserClock;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/v1/plants/{plantId}/health")
public class HealthController {
    record Check(@NotEmpty Set<String> symptoms, @Pattern(regexp = "DRY|OK|WET") String soil, boolean followUp) {}
    public record Assessment(List<Triage.Cause> causes, String disclaimer) {}
    public record Past(UUID id, String symptoms, String result, OffsetDateTime createdAt) {}

    private final JdbcClient db;
    private final GardenAccess access;
    private final JsonMapper json;
    private final UserClock clock;

    public HealthController(JdbcClient db, GardenAccess access, JsonMapper json, UserClock clock) {
        this.db = db;
        this.access = access;
        this.json = json;
        this.clock = clock;
    }

    @GetMapping
    List<Past> history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId) {
        access.requirePlant(Current.id(jwt), plantId, Role.VIEWER);
        return db.sql("select id, symptoms, result, created_at from health_assessments where plant_id = ? "
                + "order by created_at desc limit 50").param(plantId).query(Past.class).list();
    }

    @PostMapping
    @Transactional
    Assessment check(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId, @Valid @RequestBody Check c) {
        UUID me = Current.id(jwt);
        UUID gardenId = access.requirePlant(me, plantId, Role.EDITOR);
        if (!Triage.SYMPTOMS.containsAll(c.symptoms())) throw ApiException.bad("Unknown symptom");
        List<Triage.Cause> causes = Triage.assess(c.symptoms(), c.soil());
        String summary = causes.isEmpty() ? "No likely cause matched" : String.join("; ",
                causes.stream().map(x -> x.name() + " (" + x.confidence().toLowerCase() + ")").toList());
        db.sql("insert into health_assessments(plant_id, symptoms, soil, result) values (?,?,?,?)")
                .params(plantId, String.join(",", c.symptoms()), c.soil(), summary).update();
        if (c.followUp()) {
            String name = db.sql("select nickname from plants where id = ?").param(plantId).query(String.class).single();
            db.sql("insert into tasks(user_id, garden_id, title, due_on) values (?,?,?,?)")
                    .params(me, gardenId, "Check recovery of " + name, clock.today(me).plusDays(5)).update();
        }
        return new Assessment(causes, "These are possibilities from symptom rules, not a diagnosis. If the plant "
                + "keeps declining, ask a local horticulturist or agricultural extension office.");
    }
}
