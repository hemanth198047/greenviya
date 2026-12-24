package com.greenviya.restore;

import com.greenviya.common.ApiException;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Rules that stop planting where it could do harm. Grassland, wetland and standing forest are habitats in their own
 * right, so planting them needs a written case and an independent expert's approval. So do large sites.
 */
@Component
public class Safeguards {
    static final Set<String> SENSITIVE = Set.of("GRASSLAND", "WETLAND", "NATURAL_FOREST");
    static final double LARGE_SQM = 10_000;
    static final int LARGE_TREES = 1_000;

    private final JdbcClient db;

    public Safeguards(JdbcClient db) { this.db = db; }

    public record SiteState(String ecosystem, String permission, double areaSqm, boolean approved) {}

    static boolean needsReview(String ecosystem, double areaSqm, long trees) {
        return (ecosystem != null && SENSITIVE.contains(ecosystem)) || areaSqm >= LARGE_SQM || trees >= LARGE_TREES;
    }

    SiteState state(UUID projectId, UUID siteId) {
        return db.sql("select ecosystem, permission, area_sqm, exists(select 1 from site_reviews r where r.site_id = s.id "
                + "and r.status = 'APPROVED') as approved from sites s where id = ? and project_id = ?")
                .params(siteId, projectId).query(SiteState.class).optional()
                .orElseThrow(() -> ApiException.notFound("Site"));
    }

    /** trees is the number the site would hold after the change. */
    void requirePlantable(UUID projectId, UUID siteId, long trees) {
        if (siteId == null) throw ApiException.bad("Choose the site. Trees are registered against an assessed site.");
        SiteState s = state(projectId, siteId);
        if (s.ecosystem() == null) throw ApiException.bad("Record the site assessment before planting");
        if (!"OWNED".equals(s.permission()) && !"GRANTED".equals(s.permission())) {
            throw ApiException.bad("Permission to plant on this land has not been recorded as owned or granted");
        }
        if (needsReview(s.ecosystem(), s.areaSqm(), trees) && !s.approved()) {
            throw ApiException.bad(SENSITIVE.contains(s.ecosystem())
                    ? "This is a sensitive habitat. An independent expert must approve planting here first."
                    : "Planting on this scale needs approval from an independent expert first");
        }
    }
}
