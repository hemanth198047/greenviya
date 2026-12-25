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
import org.springframework.transaction.annotation.Transactional;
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
    private final PaymentProvider provider;

    public CommissionController(JdbcClient db, Audit audit, PaymentProvider provider) {
        this.provider = provider;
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

    /**
     * A payment link for what a seller still owes for a month. This is the seller paying the platform's own fee;
     * Greenviya never holds money that belongs to a seller.
     */
    @PostMapping("/market/businesses/{id}/commission/{month}/pay")
    @Transactional
    java.util.Map<String, String> pay(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable LocalDate month) {
        Statement s = mine(jwt, id).stream().filter(x -> x.month().equals(month)).findFirst()
                .orElseThrow(() -> ApiException.notFound("Statement"));
        long due = s.commissionMinor() - s.settledMinor();
        if (!provider.configured()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payment is not set up on this server");
        if (!"INR".equals(s.currency()) || due < 100) throw ApiException.bad("Nothing that can be paid online for this month");
        db.sql("select 1 from businesses where id = ? for update").param(id).query(Integer.class).single();
        var open = db.sql("select url from commission_links where business_id = ? and month = ? and amount_minor = ? and paid_at is null")
                .params(id, month, due).query(String.class).optional();
        if (open.isPresent()) return java.util.Map.of("url", open.get());
        var link = provider.createLink(due, java.util.UUID.randomUUID().toString().replace("-", ""),
                "Greenviya commission " + month.toString().substring(0, 7));
        db.sql("insert into commission_links(link_id, business_id, month, amount_minor, url) values (?,?,?,?,?)")
                .params(link.id(), id, month, due, link.url()).update();
        return java.util.Map.of("url", link.url());
    }

    /** Called for a signed payment notice. True when the link was a commission link. */
    @Transactional
    public boolean paid(String linkId, long amountPaid, String currency) {
        record Link(UUID businessId, LocalDate month, long amountMinor, boolean done) {}
        var link = db.sql("select business_id, month, amount_minor, paid_at is not null as done from commission_links "
                + "where link_id = ? for update").param(linkId).query(Link.class).optional();
        if (link.isEmpty()) return false;
        Link l = link.get();
        if (l.done() || amountPaid != l.amountMinor() || !"INR".equals(currency)) return true;
        db.sql("update commission_links set paid_at = now() where link_id = ?").param(linkId).update();
        db.sql("insert into commission_settlements(business_id, month, amount_minor, reference) values (?,?,?,?) "
                + "on conflict (business_id, month) do update set amount_minor = commission_settlements.amount_minor "
                + "+ excluded.amount_minor, reference = excluded.reference, settled_at = now()")
                .params(l.businessId(), l.month(), l.amountMinor(), linkId).update();
        return true;
    }
}
