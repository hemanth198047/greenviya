package com.greenviya.market;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Monthly commission owed by sellers. Settling happens outside Greenviya; only the fact is recorded. */
@RestController
@RequestMapping("/api/v1")
public class CommissionController {
    public record Statement(UUID businessId, String business, LocalDate month, int orders, long salesMinor,
            long commissionMinor, long settledMinor, String currency) {}
    record Settle(@Size(max = 200) String reference) {}

    private static final String STATEMENTS = """
            select b.id as business_id, b.name as business, date_trunc('month', o.completed_at)::date as month,
              count(*)::int as orders, sum(o.total_minor)::bigint as sales_minor,
              coalesce(sum(o.commission_minor), 0)::bigint as commission_minor,
              coalesce(max(s.amount_minor), 0)::bigint as settled_minor, max(o.currency) as currency
            from orders o join businesses b on b.id = o.business_id
            left join commission_settlements s on s.business_id = b.id and s.month = date_trunc('month', o.completed_at)::date
            where o.status = 'COMPLETED' and o.completed_at is not null
            """;
    private static final String GROUP = " group by b.id, b.name, 3 order by 3 desc, b.name limit 200";

    private final JdbcClient db;
    private final Audit audit;

    public CommissionController(JdbcClient db, Audit audit) {
        this.db = db;
        this.audit = audit;
    }

    @GetMapping("/market/businesses/{id}/commission")
    List<Statement> mine(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (!db.sql("select exists(select 1 from businesses where id = ? and owner_id = ?)").params(id, Current.id(jwt))
                .query(Boolean.class).single()) throw ApiException.notFound("Business");
        return db.sql(STATEMENTS + " and b.id = ?" + GROUP).param(id).query(Statement.class).list();
    }

    @AdminOnly
    @GetMapping("/admin/commission")
    List<Statement> all() { return db.sql(STATEMENTS + GROUP).query(Statement.class).list(); }

    /** Marks the month's current total as received. */
    @AdminOnly
    @PostMapping("/admin/commission/{businessId}/{month}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void settle(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID businessId, @PathVariable LocalDate month,
            @Valid @RequestBody Settle in) {
        int n = db.sql("""
                insert into commission_settlements(business_id, month, amount_minor, reference)
                select business_id, :m, coalesce(sum(commission_minor), 0), :r from orders
                where business_id = :b and status = 'COMPLETED' and date_trunc('month', completed_at)::date = :m
                group by business_id
                on conflict (business_id, month) do update set amount_minor = excluded.amount_minor,
                  reference = excluded.reference, settled_at = now()""")
                .param("b", businessId).param("m", month).param("r", in.reference()).update();
        if (n == 0) throw ApiException.notFound("Statement");
        audit.log(Current.id(jwt), "COMMISSION_SETTLED", businessId + " " + month);
    }
}
