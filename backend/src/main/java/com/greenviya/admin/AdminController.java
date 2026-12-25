package com.greenviya.admin;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.Admins;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Site-wide administration: approvals, moderation, accounts, refunds, audit log and aggregate analytics. */
@AdminOnly
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    public record Pending(UUID id, String kind, String name, String description, String locality, String status,
            String owner) {}
    public record Reported(String targetType, UUID targetId, String content, int reports, String reasons) {}
    public record Account(UUID id, String email, String displayName, OffsetDateTime createdAt, boolean suspended) {}
    public record Entry(OffsetDateTime createdAt, UUID userId, String action, String detail) {}
    public record Refund(UUID id, String businessName, long totalMinor, OffsetDateTime createdAt) {}
    public record Week(LocalDate week, int accounts) {}
    record Decision(@NotNull @Pattern(regexp = "APPROVED|REJECTED|SUSPENDED") String status, @Size(max = 500) String note) {}
    record Moderate(@NotNull @Pattern(regexp = "POST|COMMENT|PLACE|OBSERVATION|LISTING|REVIEW") String targetType,
            @NotNull UUID targetId, boolean hide) {}
    record Suspend(boolean suspended) {}

    private static final Map<String, String> TABLES = Map.of("POST", "posts", "COMMENT", "comments", "PLACE", "places",
            "OBSERVATION", "observations", "LISTING", "listings", "REVIEW", "reviews");

    private final JdbcClient db;
    private final Admins admins;
    private final Audit audit;

    public AdminController(JdbcClient db, Admins admins, Audit audit) {
        this.db = db;
        this.admins = admins;
        this.audit = audit;
    }

    @GetMapping("/businesses")
    List<Pending> businesses(@RequestParam(defaultValue = "PENDING") String status) {
        return db.sql("select b.id, b.kind, b.name, b.description, b.locality, b.status, u.email as owner "
                + "from businesses b join users u on u.id = b.owner_id where b.status = ? order by b.created_at limit 200")
                .param(status).query(Pending.class).list();
    }

    @PutMapping("/businesses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Decision in) {
        if (db.sql("update businesses set status = ?, review_note = ? where id = ?")
                .params(in.status(), in.note(), id).update() == 0) throw ApiException.notFound("Business");
        audit.log(Current.id(jwt), "BUSINESS_" + in.status(), id.toString());
    }

    @AdminOnly("MODERATION")
    @GetMapping("/reports")
    List<Reported> reports() {
        return db.sql("""
                select r.target_type, r.target_id,
                  case r.target_type
                    when 'POST' then (select body from posts where id = r.target_id)
                    when 'COMMENT' then (select body from comments where id = r.target_id)
                    when 'PLACE' then (select name || ': ' || description from places where id = r.target_id)
                    when 'OBSERVATION' then (select coalesce(name, taxon_group) || ' ' || coalesce(notes, '') from observations where id = r.target_id)
                    when 'LISTING' then (select title || ': ' || description from listings where id = r.target_id)
                    else (select coalesce(body, rating || ' stars') from reviews where id = r.target_id)
                  end as content,
                  count(*) as reports, string_agg(r.reason, ' | ') as reasons
                from reports r where not r.resolved group by r.target_type, r.target_id
                order by count(*) desc limit 200""").query(Reported.class).list();
    }

    @AdminOnly("MODERATION")
    @PostMapping("/reports/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void resolve(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Moderate in) {
        db.sql("update " + TABLES.get(in.targetType()) + " set hidden = ? where id = ?")
                .params(in.hide(), in.targetId()).update();
        db.sql("update reports set resolved = true where target_type = ? and target_id = ?")
                .params(in.targetType(), in.targetId()).update();
        audit.log(Current.id(jwt), in.hide() ? "CONTENT_HIDDEN" : "REPORT_DISMISSED", in.targetId().toString());
    }

    @GetMapping("/users")
    List<Account> users(@RequestParam String q) {
        if (q.trim().length() < 3) throw ApiException.bad("Type at least three characters");
        return db.sql("select id, email, display_name, created_at, suspended_at is not null as suspended from users "
                + "where position(:q in lower(email)) > 0 or position(:q in lower(display_name)) > 0 "
                + "order by email limit 50").param("q", q.trim().toLowerCase()).query(Account.class).list();
    }

    /** Suspension blocks use of the app and ends sessions. Export and deletion stay available. */
    @PutMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Suspend in) {
        if (admins.is(id)) throw ApiException.bad("Administrators cannot be suspended here");
        if (db.sql("update users set suspended_at = case when ? then coalesce(suspended_at, now()) end where id = ?")
                .params(in.suspended(), id).update() == 0) throw ApiException.notFound("Account");
        audit.log(Current.id(jwt), in.suspended() ? "USER_SUSPENDED" : "USER_RESTORED", id.toString());
    }

    @GetMapping("/refunds")
    List<Refund> refunds() {
        return db.sql("select id, business_name, total_minor, created_at from orders where payment_status = 'REFUND_DUE' "
                + "order by created_at").query(Refund.class).list();
    }

    /** Records that a refund was made in the payment provider's dashboard or by the seller. Moves no money. */
    @PostMapping("/refunds/{id}/done")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void refunded(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (db.sql("update orders set payment_status = 'REFUNDED' where id = ? and payment_status = 'REFUND_DUE'")
                .param(id).update() == 0) throw ApiException.notFound("Refund");
        audit.log(Current.id(jwt), "REFUND_RECORDED", id.toString());
    }

    private static final String AUDIT = "select created_at, user_id, action, detail from audit_logs where "
            + "(:q = '' or position(:q in lower(action || ' ' || coalesce(detail, '') || ' ' || coalesce(user_id::text, ''))) > 0) "
            + "order by id desc limit ";

    @GetMapping("/audit")
    List<Entry> audit(@RequestParam(defaultValue = "") String q) {
        return db.sql(AUDIT + 200).param("q", q.trim().toLowerCase()).query(Entry.class).list();
    }

    @GetMapping(value = "/audit/export", produces = "text/csv")
    String auditCsv(@RequestParam(defaultValue = "") String q) {
        var out = new StringBuilder("time,user,action,detail\n");
        for (Entry e : db.sql(AUDIT + 10000).param("q", q.trim().toLowerCase()).query(Entry.class).list()) {
            out.append(e.createdAt()).append(',').append(e.userId() == null ? "" : e.userId()).append(',')
                    .append(cell(e.action())).append(',').append(cell(e.detail())).append('\n');
        }
        return out.toString();
    }

    /** Quoted, and never starting like a spreadsheet formula. */
    private static String cell(String v) {
        if (v == null) return "";
        String safe = !v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 ? "'" + v : v;
        return '"' + safe.replace("\"", "\"\"") + '"';
    }

    /** Counts from data the product already holds. No tracking scripts or per-person profiles. */
    @GetMapping("/analytics")
    Map<String, Object> analytics() {
        Map<String, String> queries = new LinkedHashMap<>();
        queries.put("accounts", "select count(*) from users");
        queries.put("signedInLast30Days", "select count(distinct user_id) from refresh_tokens where expires_at > now()");
        queries.put("gardens", "select count(*) from gardens");
        queries.put("plants", "select count(*) from plants");
        queries.put("careRecordsLast30Days", "select count(*) from care_events where occurred_at > now() - interval '30 days'");
        queries.put("postsLast30Days", "select count(*) from posts where created_at > now() - interval '30 days'");
        queries.put("observations", "select count(*) from observations");
        queries.put("projects", "select count(*) from projects");
        queries.put("treesRegistered", "select count(*) from trees");
        queries.put("approvedBusinesses", "select count(*) from businesses where status = 'APPROVED'");
        queries.put("completedOrders", "select count(*) from orders where status = 'COMPLETED'");
        Map<String, Object> totals = new LinkedHashMap<>();
        queries.forEach((name, sql) -> totals.put(name, db.sql(sql).query(Long.class).single()));
        var weekly = db.sql("select date_trunc('week', created_at)::date as week, count(*) as accounts from users "
                + "where created_at > now() - interval '8 weeks' group by 1 order by 1").query(Week.class).list();
        return Map.of("totals", totals, "newAccountsByWeek", weekly);
    }
}
