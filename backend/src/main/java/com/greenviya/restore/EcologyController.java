package com.greenviya.restore;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Site assessment, independent expert review and cautious native species suggestions. */
@AdultOnly
@RestController
@RequestMapping("/api/v1")
public class EcologyController {
    record Assessment(
            @NotNull @Pattern(regexp = "DEGRADED|FARMLAND|URBAN|SCRUB|NATURAL_FOREST|GRASSLAND|WETLAND|OTHER") String ecosystem,
            @Size(max = 1000) String landHistory, @Size(max = 1000) String existingVegetation, @Size(max = 1000) String threats,
            @Min(0) @Max(12000) Integer annualRainfallMm,
            @NotNull @Pattern(regexp = "OWNED|GRANTED|PENDING|UNKNOWN") String permission,
            @Size(max = 200) String permissionReference) {}
    public record Review(UUID id, String status, String justification, String reviewer, String reviewerField,
            String reviewerNotes, OffsetDateTime createdAt, OffsetDateTime decidedAt) {}
    public record SiteAssessment(String ecosystem, String landHistory, String existingVegetation, String threats,
            Integer annualRainfallMm, String permission, String permissionReference) {}
    public record Detail(SiteAssessment assessment, boolean needsReview, List<String> warnings, List<Review> reviews) {}
    record Request(@NotBlank @Size(max = 2000) String justification) {}
    record Decision(@NotNull Boolean approve, @NotBlank @Size(max = 2000) String notes) {}
    public record Pending(UUID id, String project, String site, String ecosystem, double areaSqm, Integer annualRainfallMm,
            String landHistory, String existingVegetation, String threats, String justification, String plans) {}
    record Expert(@NotBlank @Email String email, @Size(max = 120) String field) {}
    public record ExpertRow(UUID id, String displayName, String email, String expertField) {}
    public record Suggestion(UUID id, String commonName, String scientificName, String nativeRange, String reviewStatus) {}
    public record Suggestions(String note, List<Suggestion> species) {}

    private final JdbcClient db;
    private final ProjectAccess access;
    private final Safeguards safeguards;
    private final Audit audit;

    public EcologyController(JdbcClient db, ProjectAccess access, Safeguards safeguards, Audit audit) {
        this.db = db;
        this.access = access;
        this.safeguards = safeguards;
        this.audit = audit;
    }

    private Safeguards.SiteState participant(Jwt jwt, UUID projectId, UUID siteId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        if (!access.participant(me, projectId)) throw ApiException.forbidden();
        return safeguards.state(projectId, siteId);
    }

    @GetMapping("/projects/{projectId}/sites/{siteId}/assessment")
    Detail get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID siteId) {
        var state = participant(jwt, projectId, siteId);
        long trees = db.sql("select greatest((select count(*) from trees where site_id = :s), "
                + "coalesce((select max(total_trees) from forest_plans where site_id = :s), 0))")
                .param("s", siteId).query(Long.class).single();
        var a = db.sql("select ecosystem, land_history, existing_vegetation, threats, annual_rainfall_mm, permission, "
                + "permission_reference from sites where id = ?").param(siteId).query(SiteAssessment.class).single();
        List<String> warnings = new ArrayList<>();
        if (state.ecosystem() == null) warnings.add("Not assessed yet. Trees cannot be registered here.");
        else if (Safeguards.SENSITIVE.contains(state.ecosystem())) {
            warnings.add("Grassland, wetland and natural forest are valuable as they are. Planting trees can damage them. "
                    + "Protecting or restoring the existing habitat is usually the better choice.");
        }
        if (state.permission() != null && !state.permission().equals("OWNED") && !state.permission().equals("GRANTED")) {
            warnings.add("Get the owner's or authority's permission before any work on the land.");
        }
        if (a.annualRainfallMm() != null && a.annualRainfallMm() < 500) {
            warnings.add("Low rainfall. Dense planting may fail or draw down water; ask a local ecologist.");
        }
        var reviews = db.sql("select r.id, r.status, r.justification, u.display_name as reviewer, u.expert_field as reviewer_field, "
                + "r.reviewer_notes, r.created_at, r.decided_at from site_reviews r left join users u on u.id = r.reviewer_id "
                + "where r.site_id = ? order by r.created_at desc").param(siteId).query(Review.class).list();
        return new Detail(a, Safeguards.needsReview(state.ecosystem(), state.areaSqm(), trees), warnings, reviews);
    }

    /** A changed assessment is a different site as far as an earlier approval is concerned. */
    @PutMapping("/projects/{projectId}/sites/{siteId}/assessment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void assess(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID siteId,
            @Valid @RequestBody Assessment in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectId);
        safeguards.state(projectId, siteId);
        int changed = db.sql("update sites set ecosystem = :e, land_history = :h, existing_vegetation = :v, threats = :t, "
                + "annual_rainfall_mm = :r, permission = :p, permission_reference = :ref where id = :id and ("
                + "ecosystem, coalesce(land_history, ''), coalesce(existing_vegetation, '')) is distinct from "
                + "(:e, coalesce(:h, ''), coalesce(:v, ''))")
                .param("e", in.ecosystem()).param("h", in.landHistory()).param("v", in.existingVegetation())
                .param("t", in.threats()).param("r", in.annualRainfallMm()).param("p", in.permission())
                .param("ref", in.permissionReference()).param("id", siteId).update();
        if (changed > 0) {
            db.sql("update site_reviews set status = 'WITHDRAWN' where site_id = ? and status in ('REQUESTED','APPROVED')")
                    .param(siteId).update();
        } else {
            db.sql("update sites set threats = ?, annual_rainfall_mm = ?, permission = ?, permission_reference = ? where id = ?")
                    .params(in.threats(), in.annualRainfallMm(), in.permission(), in.permissionReference(), siteId).update();
        }
        audit.log(me, "SITE_ASSESSED", siteId + " " + in.ecosystem() + " " + in.permission());
    }

    /** Asking for review shares the site's assessment and plans with approved experts. */
    @PostMapping("/projects/{projectId}/sites/{siteId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    void request(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID siteId,
            @Valid @RequestBody Request in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectId);
        if (safeguards.state(projectId, siteId).ecosystem() == null) throw ApiException.bad("Record the site assessment first");
        if (db.sql("select exists(select 1 from site_reviews where site_id = ? and status = 'REQUESTED')").param(siteId)
                .query(Boolean.class).single()) throw ApiException.bad("A review is already waiting");
        db.sql("insert into site_reviews(site_id, requested_by, justification) values (?,?,?)")
                .params(siteId, me, in.justification().trim()).update();
    }

    private String expertField(UUID userId) {
        return db.sql("select coalesce(expert_field, '') from users where id = ?").param(userId).query(String.class)
                .optional().filter(f -> !f.isBlank()).orElseThrow(ApiException::forbidden);
    }

    @GetMapping("/reviews/pending")
    List<Pending> pending(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        expertField(me);
        return db.sql("select r.id, p.name as project, s.name as site, s.ecosystem, s.area_sqm, s.annual_rainfall_mm, "
                + "s.land_history, s.existing_vegetation, s.threats, r.justification, "
                + "(select string_agg(f.total_trees || ' trees: ' || (select string_agg(x.species_name || ' ' || x.share_percent "
                + "|| '%', ', ') from forest_plan_species x where x.plan_id = f.id), '; ') from forest_plans f where f.site_id = s.id) as plans "
                + "from site_reviews r join sites s on s.id = r.site_id join projects p on p.id = s.project_id "
                + "where r.status = 'REQUESTED' order by r.created_at").query(Pending.class).list();
    }

    /** Only someone with no part in the project can decide. */
    @PostMapping("/reviews/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Decision in) {
        UUID me = Current.id(jwt);
        expertField(me);
        UUID project = db.sql("select s.project_id from site_reviews r join sites s on s.id = r.site_id where r.id = ?")
                .param(id).query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Review"));
        if (access.participant(me, project)) throw ApiException.bad("You take part in this project, so another expert has to review it");
        if (db.sql("update site_reviews set status = ?, reviewer_id = ?, reviewer_notes = ?, decided_at = now() "
                + "where id = ? and status = 'REQUESTED'")
                .params(in.approve() ? "APPROVED" : "REJECTED", me, in.notes().trim(), id).update() == 0) {
            throw ApiException.bad("This review has already been decided");
        }
        audit.log(me, "SITE_REVIEW", id + " " + in.approve());
    }

    @AdminOnly
    @GetMapping("/admin/experts")
    List<ExpertRow> experts() {
        return db.sql("select id, display_name, email, expert_field from users where expert_field is not null order by display_name")
                .query(ExpertRow.class).list();
    }

    /** An empty field removes the role. The administrator is responsible for checking the qualification. */
    @AdminOnly
    @PutMapping("/admin/experts")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setExpert(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Expert in) {
        String field = in.field() == null || in.field().isBlank() ? null : in.field().trim();
        if (db.sql("update users set expert_field = ? where lower(email) = lower(?)").params(field, in.email().trim()).update() == 0) {
            throw ApiException.bad("No account uses this email");
        }
        audit.log(Current.id(jwt), "EXPERT", in.email() + " " + field);
    }

    /** Trees in the catalogue whose recorded native range mentions the region. A starting list, not a prescription. */
    @GetMapping("/projects/{projectId}/sites/{siteId}/species-suggestions")
    Suggestions suggest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID siteId,
            @RequestParam @Size(min = 3, max = 60) String region) {
        var state = participant(jwt, projectId, siteId);
        if (state.ecosystem() == null) return new Suggestions("Assess the site first.", List.of());
        if (state.ecosystem().equals("GRASSLAND") || state.ecosystem().equals("WETLAND")) {
            return new Suggestions("No trees are suggested for grassland or wetland. Ask an ecologist about restoring the habitat itself.", List.of());
        }
        if (region.trim().length() < 3) throw ApiException.bad("Enter a region, such as India");
        var found = db.sql("select id, common_name, scientific_name, native_range, review_status from species "
                + "where category in ('TREE','SHRUB','FRUIT') and position(lower(?) in lower(native_range)) > 0 order by common_name limit 40")
                .param(region.trim()).query(Suggestion.class).list();
        return new Suggestions(found.isEmpty()
                ? "The catalogue has no native trees recorded for that region. That does not mean there are none."
                : "Catalogue entries native to a broad region, not necessarily to your locality or soil. Confirm with a local expert.", found);
    }
}
