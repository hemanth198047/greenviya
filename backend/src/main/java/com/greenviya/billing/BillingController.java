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
    public record Payment(long amountMinor, String status, OffsetDateTime createdAt, OffsetDateTime paidAt,
            OffsetDateTime periodEnd) {}

    private final JdbcClient db;
    private final PaymentProvider provider;
    private final Audit audit;
    private final long priceMinor;

    public BillingController(JdbcClient db, PaymentProvider provider, Audit audit, AppProperties props) {
        this.db = db;
        this.provider = provider;
        this.audit = audit;
        this.priceMinor = props.plusPriceMinor();
    }

    public boolean onSale() { return provider.configured() && priceMinor >= 100; }

    @GetMapping
    Map<String, Object> history(@AuthenticationPrincipal Jwt jwt) {
        List<Payment> payments = db.sql("select amount_minor, status, created_at, paid_at, period_end "
                + "from subscription_payments where user_id = ? order by created_at desc limit 50")
                .param(Current.id(jwt)).query(Payment.class).list();
        return Map.of("onSale", onSale(), "priceMinor", priceMinor, "payments", payments);
    }

    @PostMapping("/checkout")
    @Transactional
    Map<String, String> checkout(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        if (!onSale()) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Plus is not on sale on this server");
        if (db.sql("select plan = 'PLUS' and plan_expires_at is null from users where id = ? for update").param(me)
                .query(Boolean.class).single()) {
            throw ApiException.bad("Your account already has Plus with no end date");
        }
        // Buying Plus would replace a plan an administrator gave, so it is not offered on top of one.
        if (db.sql("select plan not in ('FREE','PLUS') and (plan_expires_at is null or plan_expires_at > now()) from users where id = ?")
                .param(me).query(Boolean.class).single()) {
            throw ApiException.bad("Your account already has a larger plan");
        }
        var open = db.sql("select url from subscription_payments where user_id = ? and status = 'CREATED' "
                + "and amount_minor = ? and created_at > now() - interval '1 day' order by created_at desc limit 1")
                .params(me, priceMinor).query(String.class).optional();
        if (open.isPresent()) return Map.of("url", open.get());
        var link = provider.createLink(priceMinor, UUID.randomUUID().toString().replace("-", ""), "Greenviya Plus, 30 days");
        db.sql("insert into subscription_payments(user_id, link_id, url, amount_minor) values (?,?,?,?)")
                .params(me, link.id(), link.url(), priceMinor).update();
        return Map.of("url", link.url());
    }

    /** Called for a signed payment notice. Returns false if the link is not a subscription. Safe to repeat. */
    public boolean paid(String linkId, long amountPaid, String currency) {
        record Pending(UUID id, UUID userId, long amountMinor, String status) {}
        var found = db.sql("select id, user_id, amount_minor, status from subscription_payments where link_id = ? for update")
                .param(linkId).query(Pending.class).optional();
        if (found.isEmpty()) return false;
        Pending p = found.get();
        if ("PAID".equals(p.status())) return true;
        if (amountPaid != p.amountMinor() || !"INR".equals(currency)) {
            audit.log(p.userId(), "PAYMENT_AMOUNT_MISMATCH", p.id().toString());
            return true;
        }
        OffsetDateTime end = db.sql("update users set plan = 'PLUS', plan_expires_at = "
                + "greatest(coalesce(plan_expires_at, now()), now()) + interval '30 days' where id = ? returning plan_expires_at")
                .param(p.userId()).query(OffsetDateTime.class).single();
        db.sql("update subscription_payments set status = 'PAID', paid_at = now(), period_end = ? where id = ?")
                .params(end, p.id()).update();
        audit.log(p.userId(), "PLUS_PAID", p.id().toString());
        return true;
    }
}
