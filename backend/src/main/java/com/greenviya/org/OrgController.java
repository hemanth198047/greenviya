package com.greenviya.org;

import com.greenviya.auth.Tokens;
import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.org.OrgAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@AdultOnly
@RestController
@RequestMapping("/api/v1/organizations")
public class OrgController {
    public record Org(UUID id, String name, String orgType, String locality, String description, String role) {}
    public record Member(UUID userId, String displayName, String role) {}
    public record Dashboard(int members, int projects, int trees, int treesChecked, int treesAlive,
            double volunteerHours, int checkedClaims, int selfReportedClaims) {}
    record Input(@NotBlank @Size(max = 120) String name,
            @NotNull @Pattern(regexp = "COMPANY|NGO|SCHOOL|COLLEGE|GOVERNMENT|COMMUNITY") String orgType,
            @Size(max = 120) String locality, @Size(max = 1000) String description) {}
    record Join(@NotBlank String code) {}
    record RoleChange(@NotNull @Pattern(regexp = "ADMIN|MEMBER") String role) {}

    private static final String SELECT = "select o.id, o.name, o.org_type, o.locality, o.description, m.role "
            + "from organizations o join org_members m on m.org_id = o.id and m.user_id = :u";

    private final JdbcClient db;
    private final OrgAccess access;
    private final Audit audit;

    public OrgController(JdbcClient db, OrgAccess access, Audit audit) {
        this.db = db;
        this.access = access;
        this.audit = audit;
    }

    @GetMapping
    List<Org> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql(SELECT + " order by o.name").param("u", Current.id(jwt)).query(Org.class).list();
    }

    @GetMapping("/{id}")
    Org get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.MEMBER);
        return db.sql(SELECT + " where o.id = :o").param("u", Current.id(jwt)).param("o", id).query(Org.class).single();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Org create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        UUID id = db.sql("insert into organizations(name, org_type, locality, description) values (?,?,?,?) returning id")
                .params(in.name().trim(), in.orgType(), in.locality(), in.description()).query(UUID.class).single();
        db.sql("insert into org_members(org_id, user_id, role) values (?,?,'OWNER')").params(id, Current.id(jwt)).update();
        return get(jwt, id);
    }

    @PostMapping("/{id}/join-code")
    Map<String, String> joinCode(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.ADMIN);
        String code = Tokens.random().substring(0, 16);
        db.sql("update organizations set join_code_hash = ? where id = ?").params(Tokens.sha256(code), id).update();
        audit.log(Current.id(jwt), "ORG_JOIN_CODE", id.toString());
        return Map.of("code", code);
    }

    @PostMapping("/join-by-code")
    Map<String, UUID> join(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Join in) {
        UUID org = db.sql("select id from organizations where join_code_hash = ?")
                .param(Tokens.sha256(in.code().trim())).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.bad("This code is not valid"));
        db.sql("insert into org_members(org_id, user_id, role) values (?,?,'MEMBER') on conflict do nothing")
                .params(org, Current.id(jwt)).update();
        return Map.of("organizationId", org);
    }

    @GetMapping("/{id}/members")
    List<Member> members(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.ADMIN);
        return db.sql("select u.id as user_id, u.display_name, m.role from org_members m join users u on u.id = m.user_id "
                + "where m.org_id = ? order by u.display_name").param(id).query(Member.class).list();
    }

    @PutMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void role(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID userId,
            @Valid @RequestBody RoleChange in) {
        access.require(Current.id(jwt), id, Role.OWNER);
        if (db.sql("update org_members set role = ? where org_id = ? and user_id = ? and role <> 'OWNER'")
                .params(in.role(), id, userId).update() == 0) throw ApiException.notFound("Member");
        audit.log(Current.id(jwt), "ORG_ROLE", id + " " + userId + " " + in.role());
    }

    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID userId) {
        UUID me = Current.id(jwt);
        Role mine = access.require(me, id, me.equals(userId) ? Role.MEMBER : Role.ADMIN);
        boolean admin = db.sql("select exists(select 1 from org_members where org_id = ? and user_id = ? and role = 'ADMIN')")
                .params(id, userId).query(Boolean.class).single();
        if (admin && !me.equals(userId) && mine != Role.OWNER) throw ApiException.forbidden();
        if (db.sql("delete from org_members where org_id = ? and user_id = ? and role <> 'OWNER'")
                .params(id, userId).update() == 0) throw ApiException.bad("This member cannot be removed");
    }

    /** Totals across the organization's projects. Tree survival uses each tree's latest check. */
    public record ReportRow(String name, String category, String status, long trees, long checked, long alive,
            double volunteerHours, long checkedClaims) {}

    @GetMapping(value = "/{id}/report.csv", produces = "text/csv")
    org.springframework.http.ResponseEntity<String> report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.ADMIN);
        var rows = db.sql("""
                with latest as (select distinct on (c.tree_id) c.tree_id, c.alive from tree_checks c
                                order by c.tree_id, c.checked_on desc, c.created_at desc)
                select p.name, p.category, p.status,
                  (select count(*) from trees t where t.project_id = p.id) as trees,
                  (select count(*) from trees t join latest l on l.tree_id = t.id where t.project_id = p.id) as checked,
                  (select count(*) from trees t join latest l on l.tree_id = t.id where t.project_id = p.id and l.alive) as alive,
                  (select coalesce(sum(s.hours), 0) from signups s join activities a on a.id = s.activity_id
                     where s.attended and a.project_id = p.id)::float8 as volunteer_hours,
                  (select count(*) from impact_claims i where i.project_id = p.id and i.status = 'CHECKED') as checked_claims
                from projects p where p.org_id = :o order by p.name""").param("o", id).query(ReportRow.class).list();
        StringBuilder csv = new StringBuilder("project,category,status,trees,trees_checked,trees_alive,volunteer_hours,checked_claims\n");
        for (ReportRow r : rows) {
            csv.append(cell(r.name())).append(',').append(r.category()).append(',').append(r.status()).append(',')
                    .append(r.trees()).append(',').append(r.checked()).append(',').append(r.alive()).append(',')
                    .append(r.volunteerHours()).append(',').append(r.checkedClaims()).append('\n');
        }
        return org.springframework.http.ResponseEntity.ok().header("Content-Disposition",
                "attachment; filename=\"organisation-report.csv\"").body(csv.toString());
    }

    /** Quoted, and never readable as a spreadsheet formula. */
    private static String cell(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty() && "=+-@\t\r".indexOf(v.charAt(0)) >= 0) v = "'" + v;
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    @GetMapping("/{id}/dashboard")
    Dashboard dashboard(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.MEMBER);
        return db.sql("""
                with p as (select id from projects where org_id = :o),
                latest as (select distinct on (c.tree_id) c.alive from tree_checks c join trees t on t.id = c.tree_id
                           where t.project_id in (select id from p) order by c.tree_id, c.checked_on desc, c.created_at desc)
                select (select count(*) from org_members where org_id = :o) as members,
                  (select count(*) from p) as projects,
                  (select count(*) from trees where project_id in (select id from p)) as trees,
                  (select count(*) from latest) as trees_checked,
                  (select count(*) from latest where alive) as trees_alive,
                  (select coalesce(sum(s.hours), 0) from signups s join activities a on a.id = s.activity_id
                     where s.attended and a.project_id in (select id from p)) as volunteer_hours,
                  (select count(*) from impact_claims where status = 'CHECKED' and project_id in (select id from p)) as checked_claims,
                  (select count(*) from impact_claims where status = 'SELF_REPORTED' and project_id in (select id from p)) as self_reported_claims
                """).param("o", id).query(Dashboard.class).single();
    }
}
