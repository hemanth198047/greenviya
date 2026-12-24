package com.greenviya.csr;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.org.OrgAccess;
import com.greenviya.restore.ProjectAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * Corporate CSR and NGO programmes. A project joins only when its own manager accepts, which shares that
 * project's totals with the organization. Allocations are records; no money moves through this application.
 */
@AdultOnly
@RestController
@RequestMapping("/api/v1")
public class CsrController {
    public record Programme(UUID id, String name, String objective, Long budgetMinor, LocalDate startsOn,
            LocalDate endsOn, long allocatedMinor, int projects) {}
    public record Result(UUID projectId, String project, String status, Long allocatedMinor, int trees, int treesChecked,
            int treesAlive, double volunteerHours, int checkedFigures, int selfReportedFigures) {}
    public record Request_(UUID programmeId, String organization, String programme, String objective,
            Long allocatedMinor, String status) {}
    record Input(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 1000) String objective,
            @PositiveOrZero Long budgetMinor, @NotNull LocalDate startsOn, @NotNull LocalDate endsOn) {}
    record Link(@NotNull UUID projectId, @PositiveOrZero Long allocatedMinor) {}
    record Answer(boolean accept) {}

    private final JdbcClient db;
    private final OrgAccess orgs;
    private final ProjectAccess projects;
    private final Audit audit;

    public CsrController(JdbcClient db, OrgAccess orgs, ProjectAccess projects, Audit audit) {
        this.db = db;
        this.orgs = orgs;
        this.projects = projects;
        this.audit = audit;
    }

    private void manage(Jwt jwt, UUID orgId) {
        orgs.require(Current.id(jwt), orgId, OrgAccess.Role.ADMIN);
        if (!db.sql("select org_type in ('COMPANY','NGO') from organizations where id = ?").param(orgId)
                .query(Boolean.class).single()) throw ApiException.bad("Programmes are for companies and NGOs");
    }

    private void programmeOf(UUID orgId, UUID id) {
        if (!db.sql("select exists(select 1 from csr_programmes where id = ? and org_id = ?)").params(id, orgId)
                .query(Boolean.class).single()) throw ApiException.notFound("Programme");
    }

    @GetMapping("/organizations/{orgId}/programmes")
    List<Programme> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId) {
        manage(jwt, orgId);
        return db.sql("select c.id, c.name, c.objective, c.budget_minor, c.starts_on, c.ends_on, "
                + "(select coalesce(sum(allocated_minor), 0) from csr_projects p where p.programme_id = c.id and p.status <> 'DECLINED') as allocated_minor, "
                + "(select count(*) from csr_projects p where p.programme_id = c.id and p.status = 'ACCEPTED') as projects "
                + "from csr_programmes c where c.org_id = ? order by c.starts_on desc").param(orgId)
                .query(Programme.class).list();
    }

    @PostMapping("/organizations/{orgId}/programmes")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @Valid @RequestBody Input in) {
        manage(jwt, orgId);
        if (in.endsOn().isBefore(in.startsOn())) throw ApiException.bad("The end date is before the start date");
        return Map.of("id", db.sql("insert into csr_programmes(org_id, name, objective, budget_minor, starts_on, ends_on) "
                + "values (?,?,?,?,?,?) returning id")
                .params(orgId, in.name().trim(), in.objective().trim(), in.budgetMinor(), in.startsOn(), in.endsOn())
                .query(UUID.class).single());
    }

    @PostMapping("/organizations/{orgId}/programmes/{id}/projects")
    @ResponseStatus(HttpStatus.CREATED)
    void request(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID id,
            @Valid @RequestBody Link in) {
        manage(jwt, orgId);
        programmeOf(orgId, id);
        projects.requireReadable(Current.id(jwt), in.projectId());
        db.sql("insert into csr_projects(programme_id, project_id, allocated_minor) values (?,?,?)")
                .params(id, in.projectId(), in.allocatedMinor()).update();
    }

    private List<Result> results(UUID programmeId) {
        return db.sql("""
                select p.id as project_id, p.name as project, x.status, x.allocated_minor,
                  case when x.status = 'ACCEPTED' then (select count(*) from trees t where t.project_id = p.id) else 0 end as trees,
                  case when x.status = 'ACCEPTED' then (select count(*) from trees t where t.project_id = p.id
                        and exists(select 1 from tree_checks c where c.tree_id = t.id)) else 0 end as trees_checked,
                  case when x.status = 'ACCEPTED' then (select count(*) from trees t where t.project_id = p.id
                        and (select c.alive from tree_checks c where c.tree_id = t.id
                             order by c.checked_on desc, c.created_at desc limit 1)) else 0 end as trees_alive,
                  case when x.status = 'ACCEPTED' then (select coalesce(sum(s.hours), 0) from signups s
                        join activities a on a.id = s.activity_id where a.project_id = p.id and s.attended) else 0 end as volunteer_hours,
                  case when x.status = 'ACCEPTED' then (select count(*) from impact_claims i where i.project_id = p.id
                        and i.status = 'CHECKED') else 0 end as checked_figures,
                  case when x.status = 'ACCEPTED' then (select count(*) from impact_claims i where i.project_id = p.id
                        and i.status = 'SELF_REPORTED') else 0 end as self_reported_figures
                from csr_projects x join projects p on p.id = x.project_id where x.programme_id = ? order by p.name""")
                .param(programmeId).query(Result.class).list();
    }

    @GetMapping("/organizations/{orgId}/programmes/{id}/projects")
    List<Result> report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID id) {
        manage(jwt, orgId);
        programmeOf(orgId, id);
        return results(id);
    }

    @GetMapping(value = "/organizations/{orgId}/programmes/{id}/report.csv", produces = "text/csv")
    ResponseEntity<String> csv(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID orgId, @PathVariable UUID id) {
        manage(jwt, orgId);
        programmeOf(orgId, id);
        StringBuilder out = new StringBuilder("project,status,allocated_inr,trees_registered,trees_checked,trees_alive,"
                + "volunteer_hours,checked_figures,self_reported_figures\n");
        for (Result r : results(id)) {
            // Quote the name and defuse spreadsheet formulas.
            String name = r.project().matches("(?s)^[=+\\-@\\t\\r].*") ? "'" + r.project() : r.project();
            out.append('"').append(name.replace("\"", "\"\"")).append("\",").append(r.status()).append(',')
                    .append(r.allocatedMinor() == null ? "" : java.math.BigDecimal.valueOf(r.allocatedMinor(), 2).toPlainString())
                    .append(',').append(r.trees()).append(',').append(r.treesChecked()).append(',').append(r.treesAlive())
                    .append(',').append(r.volunteerHours()).append(',').append(r.checkedFigures()).append(',')
                    .append(r.selfReportedFigures()).append('\n');
        }
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=programme-report.csv")
                .body(out.toString());
    }

    @GetMapping("/projects/{projectId}/sponsorships")
    List<Request_> requests(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        projects.requireManager(Current.id(jwt), projectId);
        return db.sql("select c.id as programme_id, o.name as organization, c.name as programme, c.objective, "
                + "x.allocated_minor, x.status from csr_projects x join csr_programmes c on c.id = x.programme_id "
                + "join organizations o on o.id = c.org_id where x.project_id = ? order by c.starts_on desc")
                .param(projectId).query(Request_.class).list();
    }

    /** Declining an accepted programme later withdraws the sharing. */
    @PutMapping("/projects/{projectId}/sponsorships/{programmeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID programmeId,
            @RequestBody Answer in) {
        projects.requireManager(Current.id(jwt), projectId);
        String status = in.accept() ? "ACCEPTED" : "DECLINED";
        if (db.sql("update csr_projects set status = ? where programme_id = ? and project_id = ?")
                .params(status, programmeId, projectId).update() == 0) throw ApiException.notFound("Request");
        audit.log(Current.id(jwt), "CSR_" + status, projectId + " " + programmeId);
    }
}
