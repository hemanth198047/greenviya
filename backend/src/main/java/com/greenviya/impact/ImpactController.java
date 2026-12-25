package com.greenviya.impact;

import com.greenviya.common.Current;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Personal totals from gardens the user owns, so shared gardens are not counted twice. Everything is
 * user-reported. No carbon or water estimates are made.
 */
@RestController
public class ImpactController {
    public record Impact(int plantsGrowing, int treesPlanted, double gardenAreaSqm, double foodHarvestedKg,
            double compostKg, double wasteDivertedKg, String basis) {}

    private final JdbcClient db;

    public ImpactController(JdbcClient db) { this.db = db; }

    @GetMapping("/api/v1/impact")
    Impact impact(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
                with mine as (select garden_id as id from garden_members where user_id = :u and role = 'OWNER')
                select
                  (select count(*) from plants where garden_id in (select id from mine) and status = 'ACTIVE') as a,
                  (select count(*) from plants p join species s on s.id = p.species_id
                     where p.garden_id in (select id from mine) and s.category = 'TREE' and p.status = 'ACTIVE') as b,
                  (select coalesce(sum(area_sqm), 0) from gardens where id in (select id from mine)) as c,
                  (select coalesce(sum(h.weight_grams), 0) / 1000 from harvests h join plants p on p.id = h.plant_id
                     where p.garden_id in (select id from mine)) as d,
                  (select coalesce(sum(output_kg), 0) from compost_batches where garden_id in (select id from mine)) as e,
                  (select coalesce(sum(input_kg), 0) from compost_batches where garden_id in (select id from mine)) as f
                """).param("u", Current.id(jwt))
                .query((rs, n) -> new Impact(rs.getInt(1), rs.getInt(2), rs.getDouble(3), rs.getDouble(4),
                        rs.getDouble(5), rs.getDouble(6), "User-reported, not independently verified"))
                .single();
    }

    /** Totals across public projects, counted from their own records. Nothing about any one person. */
    @GetMapping("/api/v1/impact/community")
    java.util.Map<String, Object> community() {
        var out = db.sql("""
                with p as (select id from projects where visibility = 'PUBLIC')
                select (select count(*) from p) as projects,
                  (select count(*) from trees where project_id in (select id from p)) as trees_registered,
                  (select count(*) from signups s join activities a on a.id = s.activity_id
                     where s.attended and a.project_id in (select id from p)) as volunteer_attendances,
                  (select coalesce(sum(s.hours), 0) from signups s join activities a on a.id = s.activity_id
                     where s.attended and a.project_id in (select id from p)) as volunteer_hours,
                  (select count(*) from impact_claims where status = 'CHECKED' and project_id in (select id from p)) as checked_claims
                """).query().singleRow();
        out.put("basis", "Reported by public projects. Only claims marked checked were reviewed by a second person.");
        return out;
    }
}
