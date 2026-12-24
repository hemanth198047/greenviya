package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Milestones with dependencies, the risk register and starter templates. Participants only. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class PlanningController {
    public record Milestone(UUID id, String title, LocalDate dueOn, UUID dependsOn, LocalDate completedOn) {}
    public record Risk(UUID id, String title, String likelihood, String impact, String mitigation, boolean closed) {}
    public record Board(List<Milestone> milestones, List<Risk> risks) {}
    record NewMilestone(@NotBlank @Size(max = 160) String title, LocalDate dueOn, UUID dependsOn) {}
    record NewRisk(@NotBlank @Size(max = 160) String title,
            @NotNull @Pattern(regexp = "LOW|MEDIUM|HIGH") String likelihood,
            @NotNull @Pattern(regexp = "LOW|MEDIUM|HIGH") String impact, @Size(max = 500) String mitigation) {}
    record Template(@NotNull @Pattern(regexp = "TREE_PLANTING|COMMUNITY_GARDEN|CLEANUP") String template) {}
    private record Starter(List<String> milestones, List<String[]> risks) {}

    private static final Map<String, Starter> TEMPLATES = Map.of(
            "TREE_PLANTING", new Starter(List.of("Confirm land permission", "Assess the site and its ecosystem",
                    "Choose native species with a local expert", "Arrange saplings and water", "Plant",
                    "30-day survival check", "First dry season care", "One-year survival check"),
                    List.of(new String[] {"Saplings die in the dry season", "HIGH", "HIGH", "Name caretakers and plan watering"},
                            new String[] {"Grazing or damage", "MEDIUM", "HIGH", "Fence or guard young trees"},
                            new String[] {"Planting on habitat that should stay open", "LOW", "HIGH", "Assess the ecosystem first"})),
            "COMMUNITY_GARDEN", new Starter(List.of("Agree the space and get permission", "Gather volunteers",
                    "Test sunlight, water and soil", "Set budget", "Build beds", "First sowing", "Rota for upkeep"),
                    List.of(new String[] {"Volunteers drop off", "MEDIUM", "MEDIUM", "Share a simple rota"},
                            new String[] {"Water not available", "MEDIUM", "HIGH", "Confirm supply before building"})),
            "CLEANUP", new Starter(List.of("Get permission", "Arrange gloves, bags and disposal", "Brief volunteers on safety",
                    "Clean up", "Record what was collected"),
                    List.of(new String[] {"Sharp or hazardous waste", "MEDIUM", "HIGH", "Do not handle it; report to the authority"},
                            new String[] {"Nesting wildlife disturbed", "LOW", "MEDIUM", "Look first and leave nests alone"})));

    private final JdbcClient db;
    private final ProjectAccess access;

    public PlanningController(JdbcClient db, ProjectAccess access) {
        this.db = db;
        this.access = access;
    }

    private void manager(Jwt jwt, UUID projectId) { access.requireManager(Current.id(jwt), projectId); }

    @GetMapping("/plan-board")
    Board board(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        if (!access.participant(me, projectId)) throw ApiException.forbidden();
        return new Board(db.sql("select id, title, due_on, depends_on, completed_on from milestones where project_id = ? "
                        + "order by due_on nulls last, title").param(projectId).query(Milestone.class).list(),
                db.sql("select id, title, likelihood, impact, mitigation, closed from risks where project_id = ? "
                        + "order by closed, impact = 'HIGH' desc, likelihood = 'HIGH' desc, title")
                        .param(projectId).query(Risk.class).list());
    }

    @PostMapping("/milestones")
    @ResponseStatus(HttpStatus.CREATED)
    void milestone(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @Valid @RequestBody NewMilestone in) {
        manager(jwt, projectId);
        if (in.dependsOn() != null && !db.sql("select exists(select 1 from milestones where id = ? and project_id = ?)")
                .params(in.dependsOn(), projectId).query(Boolean.class).single()) throw ApiException.notFound("Milestone");
        db.sql("insert into milestones(project_id, title, due_on, depends_on) values (?,?,?,?)")
                .params(projectId, in.title().trim(), in.dueOn(), in.dependsOn()).update();
    }

    @PostMapping("/milestones/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID id) {
        manager(jwt, projectId);
        boolean blocked = db.sql("select exists(select 1 from milestones m join milestones d on d.id = m.depends_on "
                + "where m.id = ? and m.project_id = ? and d.completed_on is null)").params(id, projectId)
                .query(Boolean.class).single();
        if (blocked) throw ApiException.bad("Finish the milestone this one depends on first");
        if (db.sql("update milestones set completed_on = current_date where id = ? and project_id = ?")
                .params(id, projectId).update() == 0) throw ApiException.notFound("Milestone");
    }

    @PostMapping("/risks")
    @ResponseStatus(HttpStatus.CREATED)
    void risk(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @Valid @RequestBody NewRisk in) {
        manager(jwt, projectId);
        db.sql("insert into risks(project_id, title, likelihood, impact, mitigation) values (?,?,?,?,?)")
                .params(projectId, in.title().trim(), in.likelihood(), in.impact(), in.mitigation()).update();
    }

    @PostMapping("/risks/{id}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID id) {
        manager(jwt, projectId);
        if (db.sql("update risks set closed = true where id = ? and project_id = ?").params(id, projectId).update() == 0) {
            throw ApiException.notFound("Risk");
        }
    }

    @PostMapping("/template")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void template(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @Valid @RequestBody Template in) {
        manager(jwt, projectId);
        db.sql("select id from projects where id = ? for update").param(projectId).query(UUID.class).single();
        if (db.sql("select exists(select 1 from milestones where project_id = ?)").param(projectId).query(Boolean.class).single()) {
            throw ApiException.bad("Templates are for a project with no milestones yet");
        }
        Starter s = TEMPLATES.get(in.template());
        UUID previous = null;
        for (String title : s.milestones()) {
            previous = db.sql("insert into milestones(project_id, title, depends_on) values (?,?,?) returning id")
                    .params(projectId, title, previous).query(UUID.class).single();
        }
        for (String[] r : s.risks()) {
            db.sql("insert into risks(project_id, title, likelihood, impact, mitigation) values (?,?,?,?,?)")
                    .params(projectId, r[0], r[1], r[2], r[3]).update();
        }
    }
}
