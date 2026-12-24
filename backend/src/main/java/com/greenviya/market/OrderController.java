package com.greenviya.market;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.community.Safety;
import jakarta.validation.Valid;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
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

/** Orders and service bookings, their status changes, and reviews of completed orders. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/market/orders")
public class OrderController {
    record Line(@NotNull UUID listingId, @Min(1) @Max(1000) int quantity) {}
    record Place(@NotEmpty @Size(max = 20) List<@Valid Line> items,
            @NotNull @Pattern(regexp = "PICKUP|DELIVERY|SERVICE") String fulfilment, @Size(max = 500) String address,
            @Size(max = 30) String phone, @FutureOrPresent LocalDate preferredDate, @Size(max = 500) String note) {}
    record Action(@NotNull @Pattern(regexp = "ACCEPT|COMPLETE|CANCEL|MARK_PAID") String action) {}
    record ReviewInput(@Min(1) @Max(5) int rating, @Size(max = 1000) String body) {}
    record Row(UUID id, UUID businessId, String businessName, boolean selling, String buyer, String status,
            String paymentStatus, long totalMinor, String fulfilment, String address, String phone,
            LocalDate preferredDate, String note, OffsetDateTime createdAt, boolean reviewed, String currency) {}
    public record Item(String title, long unitPriceMinor, int quantity) {}
    public record Order(Row order, List<Item> items) {}
    private record Stocked(UUID businessId, String businessName, UUID ownerId, String kind, String title,
            long priceMinor, Integer stock) {}

    private final JdbcClient db;
    private final Safety safety;
    private final Audit audit;

    @org.springframework.beans.factory.annotation.Value("${greenviya.market.commission-percent:0}")
    private double commissionPercent;

    @org.springframework.beans.factory.annotation.Autowired
    private com.greenviya.notification.NotificationService notifications;

    public OrderController(JdbcClient db, Safety safety, Audit audit) {
        this.db = db;
        this.safety = safety;
        this.audit = audit;
    }

    /** Orders I placed (selling=false) or received for my businesses (selling=true). */
    @GetMapping
    List<Order> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "false") boolean selling) {
        return db.sql("select o.id, o.business_id, o.business_name, :selling as selling, u.display_name as buyer, "
                + "o.status, o.payment_status, o.total_minor, o.fulfilment, o.address, o.phone, o.preferred_date, "
                + "o.note, o.created_at, exists(select 1 from reviews r where r.order_id = o.id) as reviewed, o.currency "
                + "from orders o left join users u on u.id = o.buyer_id left join businesses b on b.id = o.business_id "
                + "where case when :selling then b.owner_id = :u else o.buyer_id = :u end "
                + "order by o.created_at desc limit 100")
                .param("selling", selling).param("u", Current.id(jwt)).query(Row.class).list().stream()
                .map(r -> new Order(r, db.sql("select title, unit_price_minor, quantity from order_items where order_id = ?")
                        .param(r.id()).query(Item.class).list()))
                .toList();
    }

    /** One business per order. Stock is reserved now and returned if the order is cancelled. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Map<String, UUID> place(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Place in) {
        UUID me = Current.id(jwt);
        safety.check(me, "orders", "buyer_id", 20, in.note());
        if (in.items().stream().map(Line::listingId).distinct().count() != in.items().size()) {
            throw ApiException.bad("An item is listed twice");
        }
        UUID business = null;
        String businessName = null;
        boolean service = false;
        long total = 0;
        // A fixed lock order avoids deadlocks between buyers of the same items.
        var lines = in.items().stream().sorted(java.util.Comparator.comparing(Line::listingId)).toList();
        var found = new java.util.ArrayList<Stocked>();
        for (Line line : lines) {
            Stocked s = db.sql("select l.business_id, b.name as business_name, b.owner_id, l.kind, l.title, "
                    + "l.price_minor, l.stock from listings l join businesses b on b.id = l.business_id "
                    + "where l.id = ? and l.active and not l.hidden and b.status = 'APPROVED' for update of l")
                    .param(line.listingId()).query(Stocked.class).optional()
                    .orElseThrow(() -> ApiException.bad("An item is no longer available"));
            if (s.ownerId().equals(me)) throw ApiException.bad("You cannot order from your own business");
            if (business != null && !business.equals(s.businessId())) throw ApiException.bad("Order from one seller at a time");
            business = s.businessId();
            businessName = s.businessName();
            service = "SERVICE".equals(s.kind());
            if (s.stock() != null && s.stock() < line.quantity()) throw ApiException.bad("Not enough stock of " + s.title());
            total += s.priceMinor() * line.quantity();
            found.add(s);
        }
        if (service != "SERVICE".equals(in.fulfilment())) throw ApiException.bad("Choose pickup or delivery for goods");
        if (service && in.preferredDate() == null) throw ApiException.bad("Choose a preferred date");
        if (!"PICKUP".equals(in.fulfilment()) && (blank(in.address()) || blank(in.phone()))) {
            throw ApiException.bad("An address and phone number are needed");
        }
        long deliveryFee = "DELIVERY".equals(in.fulfilment())
                ? db.sql("select delivery_fee_minor from businesses where id = ?").param(business).query(Long.class).single() : 0;
        total += deliveryFee;
        UUID id = db.sql("insert into orders(business_id, business_name, buyer_id, total_minor, fulfilment, address, "
                + "phone, preferred_date, note) values (?,?,?,?,?,?,?,?,?) returning id")
                .params(business, businessName, me, total, in.fulfilment(),
                        "PICKUP".equals(in.fulfilment()) ? null : in.address(), in.phone(), in.preferredDate(), in.note())
                .query(UUID.class).single();
        db.sql("update orders set delivery_fee_minor = ? where id = ?").params(deliveryFee, id).update();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            Stocked s = found.get(i);
            db.sql("insert into order_items(order_id, listing_id, title, unit_price_minor, quantity) values (?,?,?,?,?)")
                    .params(id, line.listingId(), s.title(), s.priceMinor(), line.quantity()).update();
            db.sql("update listings set stock = stock - ? where id = ? and stock is not null")
                    .params(line.quantity(), line.listingId()).update();
        }
        return Map.of("id", id);
    }

    /**
     * Seller: accept, complete, record direct payment, cancel. Buyer: cancel before acceptance and payment.
     * Cancelling a paid order marks a refund as due; refunds are made outside this application.
     */
    @PostMapping("/{id}/actions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void act(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Action in) {
        UUID me = Current.id(jwt);
        record State(UUID buyerId, UUID ownerId, String status, String paymentStatus) {}
        State o = db.sql("select o.buyer_id, b.owner_id, o.status, o.payment_status from orders o "
                + "left join businesses b on b.id = o.business_id where o.id = ? for update of o")
                .param(id).query(State.class).optional().orElseThrow(() -> ApiException.notFound("Order"));
        boolean seller = me.equals(o.ownerId()), buyer = me.equals(o.buyerId());
        if (!seller && !buyer) throw ApiException.notFound("Order");
        boolean open = "PLACED".equals(o.status()) || "ACCEPTED".equals(o.status());
        UUID other = seller ? o.buyerId() : o.ownerId();
        if (other != null) {
            notifications.add(other, "ORDER", "Order updated", "Open Orders to see the change.", "order:" + id + ":" + in.action());
        }
        switch (in.action()) {
            case "ACCEPT" -> {
                if (!seller || !"PLACED".equals(o.status())) throw ApiException.forbidden();
                set(id, "status", "ACCEPTED");
            }
            case "COMPLETE" -> {
                if (!seller || !"ACCEPTED".equals(o.status())) throw ApiException.forbidden();
                set(id, "status", "COMPLETED");
                db.sql("update orders set completed_at = now(), commission_minor = round(total_minor * ? / 100.0) where id = ?")
                        .params(commissionPercent, id).update();
            }
            case "MARK_PAID" -> {
                if (!seller || "CANCELLED".equals(o.status()) || !"UNPAID".equals(o.paymentStatus())) throw ApiException.forbidden();
                set(id, "payment_status", "PAID_DIRECT");
            }
            default -> {
                boolean buyerMay = buyer && "PLACED".equals(o.status()) && "UNPAID".equals(o.paymentStatus());
                if (!open || !(seller || buyerMay)) throw ApiException.forbidden();
                set(id, "status", "CANCELLED");
                if (o.paymentStatus().startsWith("PAID")) set(id, "payment_status", "REFUND_DUE");
                db.sql("update listings l set stock = l.stock + i.quantity from order_items i "
                        + "where i.order_id = ? and i.listing_id = l.id and l.stock is not null").param(id).update();
            }
        }
        audit.log(me, "ORDER_" + in.action(), id.toString());
    }

    /** column and value are constants from act(). */
    private void set(UUID id, String column, String value) {
        db.sql("update orders set " + column + " = ? where id = ?").params(value, id).update();
    }

    @PostMapping("/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    void review(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ReviewInput in) {
        UUID me = Current.id(jwt);
        safety.check(me, "reviews", "author_id", 10, in.body());
        if (db.sql("insert into reviews(order_id, business_id, author_id, rating, body) select id, business_id, ?, ?, ? "
                + "from orders where id = ? and buyer_id = ? and status = 'COMPLETED' and business_id is not null "
                + "on conflict (order_id) do nothing").params(me, in.rating(), in.body(), id, me).update() == 0) {
            throw ApiException.bad("You can review a completed order once");
        }
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
