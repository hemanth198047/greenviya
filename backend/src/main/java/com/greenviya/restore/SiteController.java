package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMin;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Planting sites (GIS) and Forest Builder plans. Exact boundaries are only shown to participants. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/projects/{projectId}/sites")
public class SiteController {
    record Row(UUID id, String name, String boundary, double areaSqm, String soilNotes, String waterSource,
            String accessNotes) {}
    public record Site(UUID id, String name, List<List<Double>> boundary, double areaSqm, String soilNotes,
            String waterSource, String accessNotes) {}
    record Input(@NotBlank @Size(max = 100) String name, @NotEmpty List<List<Double>> boundary,
            @Size(max = 500) String soilNotes, @Size(max = 200) String waterSource, @Size(max = 500) String accessNotes) {}
    record Share(UUID speciesId, @Size(max = 120) String name, @Min(1) @Max(100) int sharePercent) {}
    record PlanInput(@NotBlank @Size(max = 100) String name, @DecimalMin("0.3") double spacingM,
            @Min(1) @Max(100) int usablePercent, @Positive Double unitCost, @NotNull @Size(min = 3, max = 3) String currency,
            @NotEmpty @Size(max = 40) List<@Valid Share> species) {}
    public record PlanSpecies(String name, int sharePercent, int trees, String nativeRange, String reviewStatus) {}
    record PlanRow(UUID id, String name, double spacingM, int usablePercent, Double unitCost, String currency,
            int totalTrees) {}
    public record Plan(UUID id, String name, double spacingM, int usablePercent, int totalTrees, Double estimatedCost,
            String currency, List<PlanSpecies> species) {}

    private static final int MAX_TREES = 1_000_000;
    private final JdbcClient db;
    private final ProjectAccess access;
    private final ObjectMapper json;

    public SiteController(JdbcClient db, ProjectAccess access, ObjectMapper json) {
        this.db = db;
        this.access = access;
        this.json = json;
    }

    @GetMapping
    List<Site> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        boolean exact = access.participant(me, projectId);
        return db.sql("select id, name, boundary, area_sqm, soil_notes, water_source, access_notes from sites "
                + "where project_id = ? order by name").param(projectId).query(Row.class).list().stream()
                .map(r -> new Site(r.id(), r.name(),
                        exact ? json.readValue(r.boundary(), new TypeReference<List<List<Double>>>() {}) : List.of(),
                        r.areaSqm(), exact ? r.soilNotes() : null, exact ? r.waterSource() : null,
                        exact ? r.accessNotes() : null))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId,
            @Valid @RequestBody Input in) {
        access.requireManager(Current.id(jwt), projectId);
        double area = Geo.areaSqm(in.boundary());
        UUID id = db.sql("insert into sites(project_id, name, boundary, area_sqm, soil_notes, water_source, access_notes) "
                + "values (?,?,?,?,?,?,?) returning id")
                .params(projectId, in.name().trim(), json.writeValueAsString(in.boundary()), area, in.soilNotes(),
                        in.waterSource(), in.accessNotes())
                .query(UUID.class).single();
        return Map.of("id", id, "areaSqm", area);
    }

    private double areaOf(UUID projectId, UUID siteId) {
        return db.sql("select area_sqm from sites where id = ? and project_id = ?").params(siteId, projectId)
                .query(Double.class).optional().orElseThrow(() -> ApiException.notFound("Site"));
    }

    @GetMapping("/{siteId}/plans")
    List<Plan> plans(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID siteId) {
        access.requireReadable(Current.id(jwt), projectId);
        areaOf(projectId, siteId);
        return db.sql("select id, name, spacing_m, usable_percent, unit_cost, currency, total_trees from forest_plans "
                + "where site_id = ? order by created_at desc").param(siteId).query(PlanRow.class).list().stream()
                .map(p -> new Plan(p.id(), p.name(), p.spacingM(), p.usablePercent(), p.totalTrees(),
                        p.unitCost() == null ? null : p.unitCost() * p.totalTrees(), p.currency(),
                        db.sql("select f.species_name as name, f.share_percent, f.trees, s.native_range, s.review_status "
                                + "from forest_plan_species f left join species s on s.id = f.species_id "
                                + "where f.plan_id = ? order by f.share_percent desc, 1")
                                .param(p.id()).query(PlanSpecies.class).list()))
                .toList();
    }

    /**
     * Forest Builder: tree count = usable area / spacing squared, divided between species by share.
     * It does not judge ecological suitability; a local expert has to.
     */
    @PostMapping("/{siteId}/plans")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String, Object> plan(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId,
            @PathVariable UUID siteId, @Valid @RequestBody PlanInput in) {
        access.requireManager(Current.id(jwt), projectId);
        double usable = areaOf(projectId, siteId) * in.usablePercent() / 100.0;
        double count = Math.floor(usable / (in.spacingM() * in.spacingM()));
        if (count < 1 || count > MAX_TREES) throw ApiException.bad("This spacing gives an unworkable number of trees");
        int total = (int) count;
        if (in.species().stream().mapToInt(Share::sharePercent).sum() != 100) {
            throw ApiException.bad("Species shares must add up to 100");
        }
        UUID id = db.sql("insert into forest_plans(site_id, name, spacing_m, usable_percent, unit_cost, currency, total_trees) "
                + "values (?,?,?,?,?,?,?) returning id")
                .params(siteId, in.name().trim(), in.spacingM(), in.usablePercent(), in.unitCost(), in.currency(), total)
                .query(UUID.class).single();
        // Largest remainder, so the per-species counts add up to the total exactly.
        int[] trees = new int[in.species().size()];
        List<Integer> order = new ArrayList<>();
        int assigned = 0;
        for (int i = 0; i < trees.length; i++) {
            trees[i] = (int) ((long) total * in.species().get(i).sharePercent() / 100);
            assigned += trees[i];
            order.add(i);
        }
        order.sort((a, b) -> Long.compare((long) total * in.species().get(b).sharePercent() % 100,
                (long) total * in.species().get(a).sharePercent() % 100));
        for (int i = 0; i < total - assigned; i++) trees[order.get(i)]++;
        for (int i = 0; i < trees.length; i++) {
            Share s = in.species().get(i);
            String name = s.speciesId() == null ? (s.name() == null ? "" : s.name().trim())
                    : db.sql("select common_name from species where id = ?").param(s.speciesId()).query(String.class)
                            .optional().orElseThrow(() -> ApiException.notFound("Species"));
            if (name.isEmpty()) throw ApiException.bad("Every species needs a name");
            db.sql("insert into forest_plan_species(plan_id, species_id, species_name, share_percent, trees) values (?,?,?,?,?)")
                    .params(id, s.speciesId(), name, s.sharePercent(), trees[i]).update();
        }
        return Map.of("id", id, "totalTrees", total);
    }
}
