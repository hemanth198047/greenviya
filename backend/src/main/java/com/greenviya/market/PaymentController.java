package com.greenviya.market;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1")
public class PaymentController {
    private final JdbcClient db;
    private final PaymentProvider provider;
    private final Audit audit;
    private final ObjectMapper json;
    private final com.greenviya.billing.BillingController billing;
    private final CommissionController commission;

    public PaymentController(JdbcClient db, PaymentProvider provider, Audit audit, ObjectMapper json,
                             com.greenviya.billing.BillingController billing, CommissionController commission) {
        this.commission = commission;
        this.billing = billing;
        this.db = db;
        this.provider = provider;
        this.audit = audit;
        this.json = json;
    }

    /** A hosted payment page for an accepted, unpaid order. The amount always comes from the stored order. */
    @AdultOnly
    @PostMapping("/market/orders/{id}/payment-link")
    @Transactional
    Map<String, String> link(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (!provider.configured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payment is not configured. Pay the seller directly.");
        }
        record Payable(long totalMinor, String status, String paymentStatus, String businessName, String currency) {}
        Payable o = db.sql("select total_minor, status, payment_status, business_name, currency from orders "
                + "where id = ? and buyer_id = ? for update").params(id, Current.id(jwt)).query(Payable.class).optional()
                .orElseThrow(() -> ApiException.notFound("Order"));
        if (!"ACCEPTED".equals(o.status()) || !"UNPAID".equals(o.paymentStatus())) {
            throw ApiException.bad("This order is not awaiting payment");
        }
        if (!"INR".equals(o.currency())) throw ApiException.bad("Online payment is for rupee orders only. Pay the seller directly.");
        var existing = db.sql("select url from payments where order_id = ? and status = 'CREATED' "
                + "order by created_at desc limit 1").param(id).query(String.class).optional();
        if (existing.isPresent()) return Map.of("url", existing.get());
        UUID payment = UUID.randomUUID();
        var made = provider.createLink(o.totalMinor(), payment.toString().replace("-", ""),
                "Greenviya order from " + o.businessName());
        db.sql("insert into payments(id, order_id, provider, link_id, url, amount_minor) values (?,?,?,?,?,?)")
                .params(payment, id, provider.name(), made.id(), made.url(), o.totalMinor()).update();
        return Map.of("url", made.url());
    }

    /**
     * Called by the provider without a user session, so the signature is the only proof of origin. Safe to
     * receive more than once.
     */
    @PostMapping("/payments/razorpay/webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void webhook(@RequestBody byte[] body,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        if (!provider.authentic(body, signature)) throw ApiException.unauthorized("Invalid signature");
        JsonNode event = json.readTree(body);
        if (!"payment_link.paid".equals(event.path("event").asString(""))) return;
        JsonNode link = event.path("payload").path("payment_link").path("entity");
        record Pending(UUID id, UUID orderId, long amountMinor, String status) {}
        var found = db.sql("select id, order_id, amount_minor, status from payments where link_id = ? for update")
                .param(link.path("id").asString("")).query(Pending.class).optional();
        if (found.isEmpty()) {
            if (commission.paid(link.path("id").asString(""), link.path("amount_paid").asLong(-1), link.path("currency").asString(""))) return;
            if (billing.paid(link.path("id").asString(""), link.path("amount_paid").asLong(-1), link.path("currency").asString(""))) return;
            audit.log(null, "PAYMENT_UNKNOWN_LINK", link.path("id").asString(""));
            return;
        }
        Pending p = found.get();
        if ("PAID".equals(p.status())) return;
        if (link.path("amount_paid").asLong(-1) != p.amountMinor() || !"INR".equals(link.path("currency").asString(""))) {
            audit.log(null, "PAYMENT_AMOUNT_MISMATCH", p.orderId().toString());
            return;
        }
        db.sql("update payments set status = 'PAID', paid_at = now() where id = ?").param(p.id()).update();
        // Money for a cancelled or already-paid order has to go back.
        db.sql("update orders set payment_status = case when status = 'CANCELLED' or payment_status <> 'UNPAID' "
                + "then 'REFUND_DUE' else 'PAID_ONLINE' end where id = ?").param(p.orderId()).update();
        audit.log(null, "PAYMENT_RECEIVED", p.orderId().toString());
    }
}
