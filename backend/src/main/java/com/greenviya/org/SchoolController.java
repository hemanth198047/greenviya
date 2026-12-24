package com.greenviya.org;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.org.OrgAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * School and college classes, managed by adult staff. Pupils have no accounts and are not named:
 * progress is recorded for teams.
 */
@AdultOnly
@RestController
@RequestMapping("/api/v1/organizations/{orgId}/classes")
public class SchoolController {
    public record SchoolClass(UUID id, String name, String yearLabel, int teams, int activities, int completions) {}
    public record Team(UUID id, String name) {}
    public record Activity(UUID id, String title, String instructions, LocalDate dueOn, List<UUID> completedBy) {}
    record Row(UUID id, String title, String instructions, LocalDate dueOn, String completed) {}
    record ClassInput(@NotBlank @Size(max = 80) String name, @Size(max = 40) String yearLabel) {}
    record TeamInput(@NotBlank @Size(max = 40) String name) {}
    record ActivityInput(@NotBlank @Size(max = 120) String title, @Size(max = 1000) String instructions, LocalDate dueOn) {}

    private final JdbcClient db;
    private final OrgAccess access;

    public SchoolController(JdbcClient db, OrgAccess access) {
        this.db = db;
        this.access = access;
    }

    private void staff(Jwt jwt, UUID orgId) {
        access.require(Current.id(jwt), orgId, Role.ADMIN);
        boolean school = db.sql("select org_type in ('SCHOOL','COLLEGE') from organizations where id = ?")
                .param(orgId).query(Boolean.class).single();
        if (!school) throw ApiException.bad("Classes are available to schools and colleges");
    }

    private void classOf(UUID orgId, UUID classId) {
        if (!db.sql("select exists(select 1 from school_classes where id = ? and org_id = ?)")
                .params(classId, orgId).query(Boolean.class).single()) throw ApiException.notFound("Class");
    }

    @GetMapping
    List<SchoolClass> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId) {
        staff(jwt, orgId);
        return db.sql("""
                select c.id, c.name, c.year_label,
                  (select count(*) from class_teams t where t.class_id = c.id) as teams,
                  (select count(*) from class_activities a where a.class_id = c.id) as activities,
                  (select count(*) from team_completions x join class_activities a on a.id = x.activity_id
                     where a.class_id = c.id) as completions
                from school_classes c where c.org_id = ? order by c.name""")
                .param(orgId).query(SchoolClass.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId,
            @Valid @RequestBody ClassInput in) {
        staff(jwt, orgId);
        return Map.of("id", db.sql("insert into school_classes(org_id, name, year_label) values (?,?,?) returning id")
                .params(orgId, in.name().trim(), in.yearLabel()).query(UUID.class).single());
    }

    @GetMapping("/{classId}/teams")
    List<Team> teams(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID classId) {
        staff(jwt, orgId);
        classOf(orgId, classId);
        return db.sql("select id, name from class_teams where class_id = ? order by name").param(classId)
                .query(Team.class).list();
    }

    @PostMapping("/{classId}/teams")
    @ResponseStatus(HttpStatus.CREATED)
    void addTeam(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID classId,
            @Valid @RequestBody TeamInput in) {
        staff(jwt, orgId);
        classOf(orgId, classId);
        db.sql("insert into class_teams(class_id, name) values (?,?)").params(classId, in.name().trim()).update();
    }

    @GetMapping("/{classId}/activities")
    List<Activity> activities(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID classId) {
        staff(jwt, orgId);
        classOf(orgId, classId);
        return db.sql("""
                select a.id, a.title, a.instructions, a.due_on,
                  (select string_agg(x.team_id::text, ',') from team_completions x where x.activity_id = a.id) as completed
                from class_activities a where a.class_id = ? order by a.due_on nulls last, a.title""")
                .param(classId).query(Row.class).list().stream()
                .map(r -> new Activity(r.id(), r.title(), r.instructions(), r.dueOn(), r.completed() == null
                        ? List.of() : java.util.Arrays.stream(r.completed().split(",")).map(UUID::fromString).toList()))
                .toList();
    }

    @PostMapping("/{classId}/activities")
    @ResponseStatus(HttpStatus.CREATED)
    void addActivity(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID classId,
            @Valid @RequestBody ActivityInput in) {
        staff(jwt, orgId);
        classOf(orgId, classId);
        db.sql("insert into class_activities(class_id, title, instructions, due_on) values (?,?,?,?)")
                .params(classId, in.title().trim(), in.instructions(), in.dueOn()).update();
    }

    @PutMapping("/{classId}/activities/{activityId}/teams/{teamId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID classId,
            @PathVariable UUID activityId, @PathVariable UUID teamId) {
        staff(jwt, orgId);
        classOf(orgId, classId);
        // Both the activity and the team must belong to this class.
        int rows = db.sql("insert into team_completions(activity_id, team_id) select a.id, t.id from class_activities a, "
                + "class_teams t where a.id = ? and t.id = ? and a.class_id = ? and t.class_id = ? "
                + "on conflict (activity_id, team_id) do update set completed_on = team_completions.completed_on")
                .params(activityId, teamId, classId, classId).update();
        if (rows == 0) throw ApiException.notFound("Activity or team");
    }
}
