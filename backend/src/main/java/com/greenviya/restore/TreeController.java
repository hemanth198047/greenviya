package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Tree lifecycle: registration, repeated checks, survival and a due list. Participants only. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/projects/{projectId}/trees")
public class TreeController {
    public record Tree(UUID id, String tag, String speciesName, LocalDate plantedOn, Double latitude, Double longitude,
            LocalDate lastChecked, Boolean alive, String health, Double heightCm) {}
    public record Summary(int registered, int checked, int alive, int dead, int dueForCheck) {}
    record Input(UUID siteId, @NotBlank @Size(max = 120) String speciesName,
            @NotBlank @Size(max = 20) @Pattern(regexp = "[A-Za-z0-9-]+") String tagPrefix,
            @Min(1) @Max(500) int count, @NotNull @PastOrPresent LocalDate plantedOn,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude) {}
    record Check(@NotNull @PastOrPresent LocalDate checkedOn, @NotNull Boolean alive,
            @Pattern(regexp = "GOOD|FAIR|POOR") String health, @PositiveOrZero Double heightCm,
            @Size(max = 500) String notes, @Size(max = 64) String clientRef) {}

    static final int CHECK_DAYS = 90;
    private static final String SELECT = """
            select t.id, t.tag, t.species_name, t.planted_on, t.latitude, t.longitude,
                   c.checked_on as last_checked, c.alive, c.health, c.height_cm
            from trees t left join lateral (select * from tree_checks x where x.tree_id = t.id
                 order by x.checked_on desc, x.created_at desc limit 1) c on true
            where t.project_id = :p
            """;
    private static final String DUE = " and coalesce(c.alive, true) "
            + "and coalesce(c.checked_on, t.planted_on) < current_date - " + CHECK_DAYS;

    private final JdbcClient db;
    private final ProjectAccess access;
    private final Safeguards safeguards;

    public TreeController(JdbcClient db, ProjectAccess access, Safeguards safeguards) {
        this.safeguards = safeguards;
        this.db = db;
        this.access = access;
    }

    private UUID participant(Jwt jwt, UUID projectId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        if (!access.participant(me, projectId)) throw ApiException.forbidden();
        return me;
    }

    @GetMapping
    List<Tree> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId,
            @RequestParam(defaultValue = "false") boolean due, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "") String q) {
        participant(jwt, projectId);
        // 1000 trees a page; q narrows by tag or species.
        String find = q.isBlank() ? "" : " and (position(:q in lower(t.tag)) > 0 or position(:q in lower(t.species_name)) > 0)";
        var query = db.sql(SELECT + (due ? DUE : "") + find + " order by t.tag limit 1000 offset :o").param("p", projectId)
                .param("o", Math.max(0, Math.min(page, 1000)) * 1000);
        if (!q.isBlank()) query = query.param("q", q.trim().toLowerCase());
        return query.query(Tree.class).list();
    }

    /** Totals only, so anyone who can see the project can see them. */
    @GetMapping("/summary")
    Summary summary(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        access.requireReadable(Current.id(jwt), projectId);
        return db.sql("select count(*) as registered, count(last_checked) as checked, "
                + "count(*) filter (where alive) as alive, count(*) filter (where alive = false) as dead, "
                + "(select count(*) from (" + SELECT + DUE + ") d) as due_for_check from (" + SELECT + ") s")
                .param("p", projectId).query(Summary.class).single();
    }

    /** Registers a batch of trees with sequential tags. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void register(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectId);
        // Serialise tag numbering and the per-site count for each project.
        db.sql("select id from projects where id = ? for update").param(projectId).query(UUID.class).single();
        long onSite = db.sql("select count(*) from trees where site_id = ?").param(in.siteId()).query(Long.class).single();
        safeguards.requirePlantable(projectId, in.siteId(), onSite + in.count());
        int last = db.sql("select coalesce(max(substring(tag from '-([0-9]+)$')::int), 0) from trees "
                + "where project_id = ? and regexp_replace(tag, '-[0-9]+$', '') = ?")
                .params(projectId, in.tagPrefix()).query(Integer.class).single();
        for (int i = 1; i <= in.count(); i++) {
            db.sql("insert into trees(project_id, site_id, species_name, tag, planted_on, latitude, longitude, created_by) "
                    + "values (?,?,?,?,?,?,?,?)")
                    .params(projectId, in.siteId(), in.speciesName().trim(), "%s-%04d".formatted(in.tagPrefix(), last + i),
                            in.plantedOn(), in.latitude(), in.longitude(), me)
                    .update();
        }
    }

    @PostMapping("/{treeId}/checks")
    @ResponseStatus(HttpStatus.CREATED)
    void check(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID treeId,
            @Valid @RequestBody Check in) {
        UUID me = participant(jwt, projectId);
        LocalDate planted = db.sql("select planted_on from trees where id = ? and project_id = ?")
                .params(treeId, projectId).query(LocalDate.class).optional()
                .orElseThrow(() -> ApiException.notFound("Tree"));
        if (in.checkedOn().isBefore(planted)) throw ApiException.bad("The check is dated before planting");
        db.sql("insert into tree_checks(tree_id, checked_by, checked_on, alive, health, height_cm, notes, client_ref) values (?,?,?,?,?,?,?,?) on conflict (tree_id, client_ref) do nothing")
                .params(treeId, me, in.checkedOn(), in.alive(), in.health(), in.heightCm(), in.notes(), in.clientRef()).update();
    }

    @GetMapping(value = "/export", produces = "text/csv")
    ResponseEntity<String> export(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectId);
        StringBuilder csv = new StringBuilder("tag,species,planted_on,latitude,longitude,last_checked,alive,health,height_cm\n");
        for (Tree t : db.sql(SELECT + " order by t.tag").param("p", projectId).query(Tree.class).list()) {
            csv.append(String.join(",", cell(t.tag()), cell(t.speciesName()), cell(t.plantedOn()), cell(t.latitude()),
                    cell(t.longitude()), cell(t.lastChecked()), cell(t.alive()), cell(t.health()), cell(t.heightCm())))
                    .append('\n');
        }
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=trees.csv")
                .body(csv.toString());
    }

    /** Quotes every value and defuses spreadsheet formulas in user text. */
    private static String cell(Object value) {
        if (value == null) return "";
        String s = value.toString();
        if (value instanceof String && !s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
