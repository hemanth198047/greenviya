package com.greenviya.billing;

import com.greenviya.common.ApiException;
import com.greenviya.common.AppProperties;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.market.PaymentProvider;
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

/** Buys 30 days of Plus at a time through a hosted payment page. Nothing renews by itself. */
@RestController
@RequestMapping("/api/v1/me/billing")
public class BillingController {
    public record Payment(String plan, long amountMinor, String status, OffsetDateTime createdAt, OffsetDateTime paidAt,
            OffsetDateTime periodEnd) {}

    private final JdbcClient db;
    private final PaymentProvider provider;
    private final Audit audit;
    private final long priceMinor;
    private final org.springframework.core.env.Environment env;
    private static final List<String> PLANS = List.of("PLUS", "FAMILY", "PROFESSIONAL", "COMMUNITY", "ENTERPRISE");
    record Choice(@jakarta.validation.constraints.Pattern(regexp = "PLUS|FAMILY|PROFESSIONAL|COMMUNITY|ENTERPRISE") String plan) {}

    /** Plus keeps its old setting; the others are priced by PLAN_PRICE_<NAME>_MINOR. Zero means not on sale. */
    private long price(String plan) {
        return "PLUS".equals(plan) ? priceMinor : env.getProperty("PLAN_PRICE_" + plan + "_MINOR", Long.class, 0L);
    }

    public BillingController(JdbcClient db, PaymentProvider provider, Audit audit, AppProperties props,
            org.springframework.core.env.Environment env) {
        this.env = env;
        this.db = db;
        this.provider = provider;
        this.audit = audit;
        this.priceMinor = props.plusPriceMinor();
    }

    public boolean onSale() { return PLANS.stream().anyMatch(this::onSale); }

    private boolean onSale(String plan) { return provider.configured() && price(plan) >= 100; }

    @GetMapping
    Map<String, Object> history(@AuthenticationPrincipal Jwt jwt) {
        List<Payment> payments = db.sql("select plan, amount_minor, status, created_at, paid_at, period_end "
                + "from subscription_payments where user_id = ? order by created_at desc limit 50")
                .param(Current.id(jwt)).query(Payment.class).list();
        return Map.of("onSale", onSale(), "priceMinor", priceMinor, "payments", payments, "plans", PLANS.stream()
                .filter(this::onSale).map(p -> Map.<String, Object>of("plan", p, "priceMinor", price(p))).toList());
    }

    @PostMapping("/checkout")
    @Transactional
    Map<String, String> checkout(@AuthenticationPrincipal Jwt jwt, @jakarta.validation.Valid @RequestBody(required = false) Choice in) {
        UUID me = Current.id(jwt);
        String plan = in == null || in.plan() == null ? "PLUS" : in.plan();
        if (!onSale(plan)) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "That plan is not on sale on this server");
        // One plan at a time: paying for another would throw away what is left of the current one.
        if (db.sql("select plan <> 'FREE' and (plan_expires_at is null or (plan <> ? and plan_expires_at > now())) "
                + "from users where id = ? for update").params(plan, me).query(Boolean.class).single()) {
            throw ApiException.bad("Your account already has a plan. A different one can be bought when it ends.");
        }
        long amount = price(plan);
        var open = db.sql("select url from subscription_payments where user_id = ? and status = 'CREATED' and plan = ? "
                + "and amount_minor = ? and created_at > now() - interval '1 day' order by created_at desc limit 1")
                .params(me, plan, amount).query(String.class).optional();
        if (open.isPresent()) return Map.of("url", open.get());
        var link = provider.createLink(amount, UUID.randomUUID().toString().replace("-", ""),
                "Greenviya " + plan.charAt(0) + plan.substring(1).toLowerCase() + ", 30 days");
        db.sql("insert into subscription_payments(user_id, link_id, url, amount_minor, plan) values (?,?,?,?,?)")
                .params(me, link.id(), link.url(), amount, plan).update();
        return Map.of("url", link.url());
    }

    /** Called for a signed payment notice. Returns false if the link is not a subscription. Safe to repeat. */
    public boolean paid(String linkId, long amountPaid, String currency) {
        record Pending(UUID id, UUID userId, long amountMinor, String status, String plan) {}
        var found = db.sql("select id, user_id, amount_minor, status, plan from subscription_payments where link_id = ? for update")
                .param(linkId).query(Pending.class).optional();
        if (found.isEmpty()) return false;
        Pending p = found.get();
        if ("PAID".equals(p.status())) return true;
        if (amountPaid != p.amountMinor() || !"INR".equals(currency)) {
            audit.log(p.userId(), "PAYMENT_AMOUNT_MISMATCH", p.id().toString());
            return true;
        }
        OffsetDateTime end = db.sql("update users set plan_expires_at = "
                + "greatest(case when plan = :p then coalesce(plan_expires_at, now()) else now() end, now()) + interval '30 days', "
                + "plan = :p where id = :u returning plan_expires_at")
                .param("p", p.plan()).param("u", p.userId()).query(OffsetDateTime.class).single();
        db.sql("update subscription_payments set status = 'PAID', paid_at = now(), period_end = ? where id = ?")
                .params(end, p.id()).update();
        audit.log(p.userId(), "PLAN_PAID", p.id().toString());
        return true;
    }
}
