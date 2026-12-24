package com.greenviya.admin;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.AppProperties;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** System health, settings in force, AI use, subscriptions, announcements and adoption figures. */
@AdminOnly
@RestController
@RequestMapping("/api/v1/admin")
public class OperationsController {
    record Announce(@NotBlank @Size(max = 100) String title, @NotBlank @Size(max = 500) String body) {}
    public record Cost(String feature, long calls, long failed, long inputTokens, long outputTokens) {}
    public record Plans(String plan, long accounts) {}

    private final JdbcClient db;
    private final AppProperties props;
    private final NotificationService notifications;
    private final Audit audit;
    private final double commissionPercent;
    private final com.greenviya.common.RequestLog requestLog;
    private final double inputCost, outputCost;

    public OperationsController(JdbcClient db, AppProperties props, NotificationService notifications, Audit audit,
            @Value("${greenviya.market.commission-percent:0}") double commissionPercent,
            com.greenviya.common.RequestLog requestLog, @Value("${AI_INPUT_COST_PER_MTOK:0}") double inputCost,
            @Value("${AI_OUTPUT_COST_PER_MTOK:0}") double outputCost) {
        this.requestLog = requestLog;
        this.inputCost = inputCost;
        this.outputCost = outputCost;
        this.db = db;
        this.props = props;
        this.notifications = notifications;
        this.audit = audit;
        this.commissionPercent = commissionPercent;
    }

    /** Estimated from the prices the operator configured; the provider's bill is the real figure. */
    @GetMapping("/ai-cost")
    Map<String, Object> aiCost() {
        return db.sql("select coalesce(sum(input_tokens), 0) as i, coalesce(sum(output_tokens), 0) as o from ai_usage "
                + "where created_at > now() - interval '30 days'").query((rs, n) -> Map.<String, Object>of(
                "priced", inputCost > 0 || outputCost > 0,
                "estimate", Math.round((rs.getLong("i") * inputCost + rs.getLong("o") * outputCost) / 10_000.0) / 100.0)).single();
    }

    @GetMapping("/requests")
    Map<String, Long> requests() {
        return Map.of("sinceStart", requestLog.requests(), "serverErrors", requestLog.serverErrors(),
                "averageMillis", requestLog.averageMillis());
    }

    /** Of people who joined in a week and agreed to be counted, how many did something one and four weeks later. */
    @GetMapping("/retention")
    List<Map<String, Object>> retention() {
        return db.sql("""
                with joined as (select u.id, u.created_at from users u join profiles p on p.user_id = u.id
                    where p.analytics_consent and u.created_at > now() - interval '12 weeks'),
                  did as (select user_id, occurred_at as at from care_events union all select user_id, created_at from ai_usage
                    union all select user_id, created_at from journal_entries)
                select date_trunc('week', j.created_at)::date::text as week, count(*) as joined,
                  count(*) filter (where exists(select 1 from did d where d.user_id = j.id
                    and d.at >= j.created_at + interval '7 days' and d.at < j.created_at + interval '14 days')) as week1,
                  count(*) filter (where exists(select 1 from did d where d.user_id = j.id
                    and d.at >= j.created_at + interval '28 days' and d.at < j.created_at + interval '35 days')) as week4
                from joined j group by 1 order by 1 desc""").query().listOfRows();
    }

    @GetMapping("/system")
    Map<String, Object> system() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("database", db.sql("select 'ok'").query(String.class).single());
        out.put("filesAwaitingDeletion", count("select count(*) from file_deletions"));
        out.put("weatherProvider", orNone(props.weather().provider()));
        out.put("aiProvider", orNone(props.ai().provider()));
        out.put("aiModel", orNone(props.ai().model()));
        out.put("aiDailyLimit", props.ai().dailyLimit());
        out.put("commissionPercent", commissionPercent);
        Runtime r = Runtime.getRuntime();
        out.put("memoryUsedMb", (r.totalMemory() - r.freeMemory()) / 1_000_000);
        return out;
    }

    /** Token counts only; prices differ by provider and change, so money is not estimated here. */
    @GetMapping("/ai-usage")
    List<Cost> aiUsage() {
        return db.sql("select feature, count(*) as calls, count(*) filter (where not succeeded) as failed, "
                + "coalesce(sum(input_tokens), 0) as input_tokens, coalesce(sum(output_tokens), 0) as output_tokens "
                + "from ai_usage where created_at > now() - interval '30 days' group by feature order by feature")
                .query(Cost.class).list();
    }

    @GetMapping("/subscriptions")
    List<Plans> subscriptions() {
        return db.sql("select case when plan_expires_at < now() then 'FREE' else plan end as plan, count(*) as accounts "
                + "from users group by 1 order by 1").query(Plans.class).list();
    }

    /** Only people who agreed to analytics are counted. */
    @GetMapping("/adoption")
    Map<String, Long> adoption() {
        String base = "select count(*) from users u join profiles p on p.user_id = u.id where p.analytics_consent ";
        Map<String, Long> out = new LinkedHashMap<>();
        out.put("consented", count(base));
        out.put("finishedSetup", count(base + "and p.onboarded"));
        out.put("joinedOver30DaysAgo", count(base + "and u.created_at < now() - interval '30 days'"));
        out.put("ofThoseActiveLast30Days", count(base + "and u.created_at < now() - interval '30 days' and exists("
                + "select 1 from care_events c where c.user_id = u.id and c.occurred_at > now() - interval '30 days')"));
        return out;
    }

    @PostMapping("/announcements")
    Map<String, Integer> announce(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Announce in) {
        String key = "announce:" + UUID.randomUUID();
        List<UUID> everyone = db.sql("select id from users").query(UUID.class).list();
        everyone.forEach(id -> notifications.add(id, "ANNOUNCEMENT", in.title(), in.body(), key));
        audit.log(Current.id(jwt), "ANNOUNCE", in.title());
        return Map.of("sent", everyone.size());
    }

    private long count(String sql) { return db.sql(sql).query(Long.class).single(); }

    private static String orNone(String v) { return v == null || v.isBlank() ? "not configured" : v; }
}
