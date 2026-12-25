package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.community.Safety;
import com.greenviya.org.OrgAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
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
@RequestMapping("/api/v1/projects")
public class ProjectController {
    public record Project(UUID id, UUID orgId, String organization, String name, String goal, String description,
            String category, String locality, String visibility, String status, Integer targetTrees) {}
    public record Detail(Project project, String role, boolean participant) {}
    public record Update(UUID id, String author, String body, OffsetDateTime createdAt) {}
    public record Member(UUID userId, String displayName, String role) {}
    record Input(UUID orgId, @NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 500) String goal,
            @Size(max = 4000) String description,
            @NotNull @Pattern(regexp = "TREE_PLANTING|MINI_FOREST|LAKE|BIODIVERSITY|CLEANUP|SOIL|WATER|OTHER") String category,
            @Size(max = 120) String locality, @NotNull @Pattern(regexp = "PUBLIC|PRIVATE") String visibility,
            @Min(0) Integer targetTrees) {}
    record Status(@NotNull @Pattern(regexp = "PLANNING|ACTIVE|MAINTENANCE|COMPLETED") String status) {}
    record Note(@NotBlank @Size(max = 2000) String body) {}
    record Staff(@NotBlank @Email String email, @NotNull @Pattern(regexp = "MANAGER|CHECKER") String role) {}

    private static final String SELECT = "select p.id, p.org_id, o.name as organization, p.name, p.goal, p.description, "
            + "p.category, p.locality, p.visibility, p.status, p.target_trees "
            + "from projects p left join organizations o on o.id = p.org_id";

    private final JdbcClient db;
    private final ProjectAccess access;
    private final OrgAccess orgs;
    private final Safety safety;
    private final Audit audit;

    public ProjectController(JdbcClient db, ProjectAccess access, OrgAccess orgs, Safety safety, Audit audit) {
        this.db = db;
        this.access = access;
        this.orgs = orgs;
        this.safety = safety;
        this.audit = audit;
    }

    @GetMapping
    List<Project> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String q) {
        return db.sql(SELECT + "\n" + """
                 where (p.visibility = 'PUBLIC'
                     or exists(select 1 from project_members m where m.project_id = p.id and m.user_id = :u)
                     or exists(select 1 from org_members x where x.org_id = p.org_id and x.user_id = :u))
                   and (lower(p.name) like :q or lower(coalesce(p.locality, '')) like :q)
                 order by p.created_at desc limit 100""")
                .param("u", Current.id(jwt)).param("q", "%" + q.trim().toLowerCase() + "%")
                .query(Project.class).list();
    }

    @GetMapping("/{id}")
    Detail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, id);
        Project project = db.sql(SELECT + " where p.id = ?").param(id).query(Project.class).single();
        return new Detail(project, access.role(me, id), access.participant(me, id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String, UUID> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        if (in.orgId() != null) orgs.require(me, in.orgId(), OrgAccess.Role.ADMIN);
        UUID id = db.sql("insert into projects(org_id, name, goal, description, category, locality, visibility, target_trees) "
                + "values (?,?,?,?,?,?,?,?) returning id")
                .params(in.orgId(), in.name().trim(), in.goal().trim(), in.description(), in.category(), in.locality(),
                        in.visibility(), in.targetTrees())
                .query(UUID.class).single();
        db.sql("insert into project_members(project_id, user_id, role) values (?,?,'LEAD')").params(id, me).update();
        return Map.of("id", id);
    }

    @PutMapping("/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Status in) {
        access.requireManager(Current.id(jwt), id);
        db.sql("update projects set status = ? where id = ?").params(in.status(), id).update();
    }

    @GetMapping("/{id}/updates")
    List<Update> updates(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requireReadable(Current.id(jwt), id);
        return db.sql("select x.id, u.display_name as author, x.body, x.created_at from project_updates x "
                + "left join users u on u.id = x.author_id where x.project_id = ? order by x.created_at desc limit 100")
                .param(id).query(Update.class).list();
    }

    @PostMapping("/{id}/updates")
    @ResponseStatus(HttpStatus.CREATED)
    void post(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Note in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, id);
        safety.check(me, "project_updates", "author_id", 20, in.body());
        db.sql("insert into project_updates(project_id, author_id, body) values (?,?,?)")
                .params(id, me, in.body().trim()).update();
    }

    @GetMapping("/{id}/team")
    List<Member> team(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requireManager(Current.id(jwt), id);
        return db.sql("select u.id as user_id, u.display_name, m.role from project_members m "
                + "join users u on u.id = m.user_id where m.project_id = ? order by u.display_name")
                .param(id).query(Member.class).list();
    }

    /** Adds a manager or an impact checker who already has a Greenviya account. */
    @PostMapping("/{id}/team")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void addStaff(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Staff in) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, id);
        if (!"LEAD".equals(access.role(me, id))) throw ApiException.forbidden();
        UUID user = db.sql("select id from users where lower(email) = lower(?) and adult_confirmed_at is not null")
                .param(in.email().trim()).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.bad("No eligible account uses this email"));
        db.sql("insert into project_members(project_id, user_id, role) values (?,?,?) on conflict (project_id, user_id) "
                + "do update set role = excluded.role where project_members.role <> 'LEAD'")
                .params(id, user, in.role()).update();
        audit.log(me, "PROJECT_STAFF", id + " " + user + " " + in.role());
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, id);
        // Which organisation a project belongs to is fixed when it is created.
        db.sql("update projects set name = ?, goal = ?, description = ?, category = ?, locality = ?, visibility = ?, "
                + "target_trees = ? where id = ?").params(in.name().trim(), in.goal().trim(), in.description(), in.category(),
                in.locality(), in.visibility(), in.targetTrees(), id).update();
        audit.log(me, "PROJECT_EDITED", id.toString());
    }
}
