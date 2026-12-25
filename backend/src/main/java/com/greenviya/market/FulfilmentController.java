package com.greenviya.market;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.community.Safety;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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

/** Delivery progress, returns, quotations and a seller's own sales figures. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/market")
public class FulfilmentController {
    public record Return(String status, String reason, String sellerNote) {}
    public record Tracking(String deliveryStatus, String tracking, long deliveryFeeMinor, Return returnRequest) {}
    public record Quote(UUID id, UUID businessId, String businessName, String buyer, String details, String status,
            Long priceMinor, String quoteNote, LocalDate validUntil, OffsetDateTime createdAt, String currency) {}
    record Delivery(@NotNull @Pattern(regexp = "PREPARING|DISPATCHED|DELIVERED") String status, @Size(max = 200) String tracking) {}
    record ReturnInput(@NotBlank @Size(max = 500) String reason) {}
    record ReturnDecision(@NotNull @Pattern(regexp = "APPROVED|REJECTED|RECEIVED") String status, @Size(max = 500) String note) {}
    record Ask(@NotBlank @Size(max = 2000) String details) {}
    record Offer(@Min(100) @Max(100000000) long priceMinor, @Size(max = 1000) String note, @NotNull @FutureOrPresent LocalDate validUntil) {}
    record Fee(@Min(0) @Max(10000000) long deliveryFeeMinor) {}

    private final JdbcClient db;
    private final Safety safety;
    private final Audit audit;
    private final NotificationService notifications;

    public FulfilmentController(JdbcClient db, Safety safety, Audit audit, NotificationService notifications) {
        this.db = db;
        this.safety = safety;
        this.audit = audit;
        this.notifications = notifications;
    }

    private record Parties(UUID buyerId, UUID ownerId, String status, String fulfilment, String paymentStatus,
            boolean recent) {}

    private Parties parties(UUID orderId, UUID me) {
        Parties p = db.sql("select o.buyer_id, b.owner_id, o.status, o.fulfilment, o.payment_status, "
                + "coalesce(o.completed_at, o.created_at) > now() - interval '7 days' as recent "
                + "from orders o left join businesses b on b.id = o.business_id where o.id = ? for update of o")
                .param(orderId).query(Parties.class).optional().orElseThrow(() -> ApiException.notFound("Order"));
        if (!me.equals(p.buyerId()) && !me.equals(p.ownerId())) throw ApiException.notFound("Order");
        return p;
    }

    public record QuoteMessage(UUID id, boolean mine, String body, java.time.OffsetDateTime createdAt) {}
    record QuoteText(@NotBlank @Size(max = 1000) String body) {}
    public record Line(String title, long unitPriceMinor, int quantity) {}
    private record Head(String businessName, String buyer, String status, String paymentStatus, long totalMinor,
            long deliveryFeeMinor, String currency, java.time.OffsetDateTime createdAt) {}
    public record Summary(UUID orderId, String businessName, String buyer, String status, String paymentStatus,
            long totalMinor, long deliveryFeeMinor, String currency, java.time.OffsetDateTime createdAt, List<Line> items) {}

    /** A printable record of an order. It is not a tax invoice. */
    @GetMapping("/orders/{id}/summary")
    Summary summary(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        parties(id, Current.id(jwt));
        Head h = db.sql("select o.business_name, u.display_name as buyer, o.status, o.payment_status, o.total_minor, "
                + "o.delivery_fee_minor, o.currency, o.created_at from orders o left join users u on u.id = o.buyer_id "
                + "where o.id = ?").param(id).query(Head.class).single();
        List<Line> items = db.sql("select title, unit_price_minor, quantity from order_items where order_id = ? order by title")
                .param(id).query(Line.class).list();
        return new Summary(id, h.businessName(), h.buyer(), h.status(), h.paymentStatus(), h.totalMinor(),
                h.deliveryFeeMinor(), h.currency(), h.createdAt(), items);
    }

    private UUID quoteParty(UUID quoteId, UUID me) {
        return db.sql("select case when q.buyer_id = :me then b.owner_id else q.buyer_id end from quote_requests q "
                + "join businesses b on b.id = q.business_id where q.id = :q and (q.buyer_id = :me or b.owner_id = :me)")
                .param("me", me).param("q", quoteId).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Quotation"));
    }

    @GetMapping("/quotes/{id}/messages")
    List<QuoteMessage> quoteMessages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        quoteParty(id, me);
        return db.sql("select id, sender_id = :me as mine, body, created_at from quote_messages where quote_id = :q "
                + "order by created_at limit 200").param("me", me).param("q", id).query(QuoteMessage.class).list();
    }

    @PostMapping("/quotes/{id}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    void quoteMessage(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody QuoteText in) {
        UUID me = Current.id(jwt);
        UUID other = quoteParty(id, me);
        if (db.sql("select count(*) from quote_messages where sender_id = ? and created_at > now() - interval '1 minute'")
                .param(me).query(Integer.class).single() >= 10) {
            throw ApiException.bad("Too many messages. Wait a minute.");
        }
        db.sql("insert into quote_messages(quote_id, sender_id, body) values (?,?,?)").params(id, me, in.body().trim()).update();
        notifications.add(other, "ORDER", "Message about a quotation", "Open Quotations to read it.",
                "quote:" + id + ":" + java.time.LocalDate.now());
    }

    @GetMapping("/orders/{id}/tracking")
    @Transactional
    Tracking tracking(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        parties(id, Current.id(jwt));
        record Row(String deliveryStatus, String tracking, long deliveryFeeMinor) {}
        Row r = db.sql("select delivery_status, tracking, delivery_fee_minor from orders where id = ?").param(id).query(Row.class).single();
        Return ret = db.sql("select status, reason, seller_note from return_requests where order_id = ?").param(id)
                .query(Return.class).optional().orElse(null);
        return new Tracking(r.deliveryStatus(), r.tracking(), r.deliveryFeeMinor(), ret);
    }

    @PutMapping("/orders/{id}/delivery")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void delivery(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Delivery in) {
        UUID me = Current.id(jwt);
        Parties p = parties(id, me);
        if (!me.equals(p.ownerId()) || !"ACCEPTED".equals(p.status()) || !"DELIVERY".equals(p.fulfilment())) {
            throw ApiException.forbidden();
        }
        db.sql("update orders set delivery_status = ?, tracking = ? where id = ?").params(in.status(), in.tracking(), id).update();
        if (p.buyerId() != null) {
            notifications.add(p.buyerId(), "ORDER", "Delivery update", "Your order is now " + in.status().toLowerCase() + ".",
                    "delivery:" + id + ":" + in.status());
        }
    }

    @PostMapping("/orders/{id}/return")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void requestReturn(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ReturnInput in) {
        UUID me = Current.id(jwt);
        Parties p = parties(id, me);
        if (!me.equals(p.buyerId()) || !"COMPLETED".equals(p.status()) || "SERVICE".equals(p.fulfilment()) || !p.recent()) {
            throw ApiException.bad("Goods can be returned within seven days of completion");
        }
        if (db.sql("insert into return_requests(order_id, reason) values (?,?) on conflict do nothing")
                .params(id, in.reason().trim()).update() == 0) throw ApiException.bad("A return was already requested");
    }

    /** Receiving a return marks any payment as due for refund. Stock is not restored: returned goods need checking. */
    @PutMapping("/orders/{id}/return")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void decideReturn(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ReturnDecision in) {
        UUID me = Current.id(jwt);
        Parties p = parties(id, me);
        if (!me.equals(p.ownerId())) throw ApiException.forbidden();
        String from = "RECEIVED".equals(in.status()) ? "APPROVED" : "REQUESTED";
        if (db.sql("update return_requests set status = ?, seller_note = coalesce(?, seller_note) where order_id = ? and status = ?")
                .params(in.status(), in.note(), id, from).update() == 0) throw ApiException.bad("That step is not available");
        if ("RECEIVED".equals(in.status()) && p.paymentStatus().startsWith("PAID")) {
            db.sql("update orders set payment_status = 'REFUND_DUE' where id = ?").param(id).update();
        }
        audit.log(me, "RETURN_" + in.status(), id.toString());
    }

    @PutMapping("/businesses/{id}/delivery-fee")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void fee(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Fee in) {
        if (db.sql("update businesses set delivery_fee_minor = ? where id = ? and owner_id = ?")
                .params(in.deliveryFeeMinor(), id, Current.id(jwt)).update() == 0) throw ApiException.notFound("Business");
    }

    @GetMapping("/businesses/{id}/delivery-fee")
    Map<String, Long> fee(@PathVariable UUID id) {
        return Map.of("deliveryFeeMinor", db.sql("select delivery_fee_minor from businesses where id = ?").param(id)
                .query(Long.class).optional().orElseThrow(() -> ApiException.notFound("Business")));
    }

    @PostMapping("/businesses/{id}/quotes")
    @ResponseStatus(HttpStatus.CREATED)
    void ask(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Ask in) {
        UUID me = Current.id(jwt);
        safety.check(me, "quote_requests", "buyer_id", 10, in.details());
        UUID owner = db.sql("select owner_id from businesses where id = ? and status = 'APPROVED'").param(id)
                .query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Business"));
        if (owner.equals(me)) throw ApiException.bad("You cannot ask your own business for a quote");
        UUID quote = db.sql("insert into quote_requests(business_id, buyer_id, details) values (?,?,?) returning id")
                .params(id, me, in.details().trim()).query(UUID.class).single();
        notifications.add(owner, "ORDER", "Quotation requested", "Open Quotations to reply.", "quote:" + quote);
    }

    @GetMapping("/quotes")
    List<Quote> quotes(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "false") boolean selling) {
        return db.sql("select q.id, q.business_id, b.name as business_name, u.display_name as buyer, q.details, q.status, "
                + "q.price_minor, q.quote_note, q.valid_until, q.created_at, b.currency from quote_requests q "
                + "join businesses b on b.id = q.business_id join users u on u.id = q.buyer_id "
                + "where case when :selling then b.owner_id = :u else q.buyer_id = :u end order by q.created_at desc limit 100")
                .param("selling", selling).param("u", Current.id(jwt)).query(Quote.class).list();
    }

    @PutMapping("/quotes/{id}/offer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void offer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Offer in) {
        var buyer = db.sql("update quote_requests q set status = 'QUOTED', price_minor = ?, quote_note = ?, valid_until = ? "
                + "from businesses b where q.id = ? and b.id = q.business_id and b.owner_id = ? and b.status = 'APPROVED' "
                + "and q.status in ('REQUESTED','QUOTED') returning q.buyer_id")
                .params(in.priceMinor(), in.note(), in.validUntil(), id, Current.id(jwt)).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Quotation"));
        notifications.add(buyer, "ORDER", "Quotation received", "Open Quotations to accept or decline.",
                "quoted:" + id + ":" + System.currentTimeMillis());
    }

    /** Accepting creates an already-accepted booking at the quoted price. */
    @PostMapping("/quotes/{id}/accept")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String, UUID> accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        record Accepted(UUID businessId, String name, long priceMinor, String details, LocalDate validUntil) {}
        Accepted q = db.sql("update quote_requests q set status = 'ACCEPTED' from businesses b where q.id = ? "
                + "and q.buyer_id = ? and b.id = q.business_id and b.status = 'APPROVED' and q.status = 'QUOTED' "
                + "and q.valid_until >= current_date returning q.business_id, b.name, q.price_minor, q.details, q.valid_until")
                .params(id, me).query(Accepted.class).optional()
                .orElseThrow(() -> ApiException.bad("This quotation is no longer open"));
        UUID order = db.sql("insert into orders(business_id, business_name, buyer_id, status, total_minor, fulfilment, note) "
                + "values (?,?,?,'ACCEPTED',?,'SERVICE',?) returning id")
                .params(q.businessId(), q.name(), me, q.priceMinor(), q.details()).query(UUID.class).single();
        db.sql("insert into order_items(order_id, title, unit_price_minor, quantity) values (?, 'Quoted work', ?, 1)")
                .params(order, q.priceMinor()).update();
        audit.log(me, "QUOTE_ACCEPTED", id.toString());
        return Map.of("orderId", order);
    }

    @PostMapping("/quotes/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        if (db.sql("update quote_requests q set status = 'DECLINED' from businesses b where q.id = ? and b.id = q.business_id "
                + "and (q.buyer_id = ? or b.owner_id = ?) and q.status in ('REQUESTED','QUOTED')")
                .params(id, me, me).update() == 0) throw ApiException.notFound("Quotation");
    }

    @GetMapping("/sales")
    Map<String, Object> sales(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        var totals = db.sql("select count(*) as orders, count(*) filter (where o.status = 'COMPLETED') as completed, "
                + "coalesce(sum(o.total_minor) filter (where o.status = 'COMPLETED' and o.payment_status like 'PAID%' and o.currency = 'INR'), 0) as paid_minor "
                + "from orders o join businesses b on b.id = o.business_id where b.owner_id = ? "
                + "and o.created_at > now() - interval '90 days'").param(me).query().singleRow();
        var top = db.sql("select i.title, sum(i.quantity) as quantity from order_items i join orders o on o.id = i.order_id "
                + "join businesses b on b.id = o.business_id where b.owner_id = ? and o.status <> 'CANCELLED' "
                + "and o.created_at > now() - interval '90 days' group by i.title order by 2 desc limit 5")
                .param(me).query().listOfRows();
        // Amounts in different currencies are never added together.
        var other = db.sql("select o.currency, sum(o.total_minor) as paid_minor from orders o join businesses b on b.id = o.business_id "
                + "where b.owner_id = ? and o.currency <> 'INR' and o.status = 'COMPLETED' and o.payment_status like 'PAID%' "
                + "and o.created_at > now() - interval '90 days' group by o.currency").param(me).query().listOfRows();
        return Map.of("totals", totals, "top", top, "otherCurrencies", other);
    }
}
