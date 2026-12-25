package com.greenviya.market;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Nursery and service-provider portal, inventory, and the public catalogue. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/market")
public class BusinessController {
    public record Business(UUID id, String kind, String name, String description, String locality, String contactPhone,
            String status, String reviewNote, Double rating, int reviews, String currency) {}
    public record Listing(UUID id, UUID businessId, String businessName, String locality, String kind, String title,
            String description, long priceMinor, Integer stock, boolean active, Double rating, String currency) {}
    public record Review(UUID id, String author, int rating, String body, String sellerReply) {}
    record Currency(@NotNull @Pattern(regexp = "INR|USD|EUR|GBP|AED|SGD|AUD|CAD|LKR|NPR|BDT") String currency) {}

    /** Fixed once the business has listings or orders, so no price silently changes meaning. */
    @PutMapping("/businesses/{id}/currency")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void currency(@AuthenticationPrincipal org.springframework.security.oauth2.jwt.Jwt jwt, @PathVariable UUID id,
            @jakarta.validation.Valid @RequestBody Currency in) {
        if (!db.sql("select exists(select 1 from businesses where id = ? and owner_id = ?)")
                .params(id, com.greenviya.common.Current.id(jwt)).query(Boolean.class).single()) {
            throw com.greenviya.common.ApiException.notFound("Business");
        }
        if (db.sql("update businesses set currency = ? where id = ? "
                + "and not exists(select 1 from listings l where l.business_id = businesses.id) "
                + "and not exists(select 1 from orders o where o.business_id = businesses.id)")
                .params(in.currency(), id).update() == 0) {
            throw com.greenviya.common.ApiException.bad("Choose the currency before adding listings or taking orders");
        }
    }

    record BusinessInput(@NotNull @Pattern(regexp = "NURSERY|SERVICE") String kind, @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 2000) String description, @Size(max = 120) String locality,
            @Size(max = 30) String contactPhone) {}
    record ListingInput(@NotNull @Pattern(regexp = "PLANT|SEED|SOIL|POT|TOOL|OTHER|SERVICE") String kind,
            @NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 2000) String description,
            @Min(100) @Max(100_000_000) long priceMinor, @Min(0) @Max(1_000_000) Integer stock, boolean active) {}

    private static final String RATING = "(select avg(r.rating)::float8 from reviews r where r.business_id = b.id and not r.hidden)";
    private static final String BUSINESS = "select b.id, b.kind, b.name, b.description, b.locality, b.contact_phone, "
            + "b.status, b.review_note, " + RATING + " as rating, "
            + "(select count(*) from reviews r where r.business_id = b.id and not r.hidden) as reviews, b.currency from businesses b";
    private static final String LISTING = "select l.id, l.business_id, b.name as business_name, b.locality, l.kind, "
            + "l.title, l.description, l.price_minor, l.stock, l.active, " + RATING + " as rating, b.currency "
            + "from listings l join businesses b on b.id = l.business_id";

    private final JdbcClient db;

    public BusinessController(JdbcClient db) { this.db = db; }

    @GetMapping("/businesses/mine")
    List<Business> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql(BUSINESS + " where b.owner_id = ? order by b.name").param(Current.id(jwt))
                .query(Business.class).list();
    }

    @PostMapping("/businesses")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> register(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BusinessInput in) {
        UUID me = Current.id(jwt);
        long owned = db.sql("select count(*) from businesses where owner_id = ?").param(me).query(Long.class).single();
        if (owned >= 5) throw ApiException.bad("You can register up to five businesses");
        return Map.of("id", db.sql("insert into businesses(owner_id, kind, name, description, locality, contact_phone) "
                + "values (?,?,?,?,?,?) returning id")
                .params(me, in.kind(), in.name().trim(), in.description().trim(), in.locality(), in.contactPhone())
                .query(UUID.class).single());
    }

    /** Public to signed-in adults once approved; otherwise only the owner sees it. */
    @GetMapping("/businesses/{id}")
    Business business(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        Business b = db.sql(BUSINESS + " where b.id = ? and (b.status = 'APPROVED' or b.owner_id = ?)")
                .params(id, Current.id(jwt)).query(Business.class).optional()
                .orElseThrow(() -> ApiException.notFound("Business"));
        return owns(Current.id(jwt), id) ? b : new Business(b.id(), b.kind(), b.name(), b.description(), b.locality(),
                b.contactPhone(), b.status(), null, b.rating(), b.reviews(), b.currency());
    }

    @GetMapping("/businesses/{id}/reviews")
    List<Review> reviews(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        business(jwt, id);
        return db.sql("select r.id, u.display_name as author, r.rating, r.body, r.seller_reply from reviews r "
                + "left join users u on u.id = r.author_id where r.business_id = ? and not r.hidden "
                + "order by r.created_at desc limit 50").param(id).query(Review.class).list();
    }

    @GetMapping("/listings")
    List<Listing> search(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String kind) {
        String like = "%" + q.trim().toLowerCase() + "%";
        return db.sql(LISTING + " where b.status = 'APPROVED' and l.active and not l.hidden "
                + "and (lower(l.title) like :q or lower(coalesce(b.locality, '')) like :q or lower(b.name) like :q) "
                + "and (:k = '' or l.kind = :k) order by l.created_at desc limit 100")
                .param("q", like).param("k", kind).query(Listing.class).list();
    }

    @GetMapping("/businesses/{id}/listings")
    List<Listing> listings(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        business(jwt, id);
        return db.sql(LISTING + " where l.business_id = :b and (:own or (l.active and not l.hidden)) order by l.title")
                .param("b", id).param("own", owns(Current.id(jwt), id)).query(Listing.class).list();
    }

    @PostMapping("/businesses/{id}/listings")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> add(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ListingInput in) {
        String kind = requireOwner(Current.id(jwt), id);
        validate(kind, in);
        return Map.of("id", db.sql("insert into listings(business_id, kind, title, description, price_minor, stock, active) "
                + "values (?,?,?,?,?,?,?) returning id")
                .params(id, in.kind(), in.title().trim(), in.description().trim(), in.priceMinor(), in.stock(), in.active())
                .query(UUID.class).single());
    }

    @PutMapping("/businesses/{id}/listings/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID listingId,
            @Valid @RequestBody ListingInput in) {
        String kind = requireOwner(Current.id(jwt), id);
        validate(kind, in);
        if (db.sql("update listings set kind=?, title=?, description=?, price_minor=?, stock=?, active=? "
                + "where id=? and business_id=?")
                .params(in.kind(), in.title().trim(), in.description().trim(), in.priceMinor(), in.stock(), in.active(),
                        listingId, id).update() == 0) throw ApiException.notFound("Listing");
    }

    private void validate(String businessKind, ListingInput in) {
        boolean service = "SERVICE".equals(in.kind());
        if (service != "SERVICE".equals(businessKind)) {
            throw ApiException.bad("Nurseries list goods and service providers list services");
        }
        if (service == (in.stock() != null)) throw ApiException.bad("Goods need a stock count; services have none");
        // Protected species may not be traded as plants or seed. The list is short and not a legal reference.
        if ("PLANT".equals(in.kind()) || "SEED".equals(in.kind()) || "OTHER".equals(in.kind())) {
            boolean listed = db.sql("select exists(select 1 from sensitive_taxa where position(term in lower(?)) > 0)")
                    .param(in.title() + " " + in.description()).query(Boolean.class).single();
            if (listed) throw ApiException.bad("This names a protected or sensitive species and cannot be listed");
            String reason = db.sql("select reason from restricted_taxa where position(term in lower(?)) > 0 limit 1")
                    .param(in.title() + " " + in.description()).query(String.class).optional().orElse(null);
            if (reason != null) throw ApiException.bad("This species is restricted: " + reason);
        }
    }

    private boolean owns(UUID me, UUID id) {
        return db.sql("select exists(select 1 from businesses where id = ? and owner_id = ?)").params(id, me)
                .query(Boolean.class).single();
    }

    private String requireOwner(UUID me, UUID id) {
        return db.sql("select kind from businesses where id = ? and owner_id = ?").params(id, me).query(String.class)
                .optional().orElseThrow(() -> ApiException.notFound("Business"));
    }

    /** A changed name or description goes back for approval, so an approved page cannot become something else. */
    @PutMapping("/businesses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody BusinessInput in) {
        if (db.sql("update businesses set status = case when status = 'APPROVED' and (name <> :n or description <> :d) "
                + "then 'PENDING' else status end, name = :n, description = :d, locality = :l, contact_phone = :p "
                + "where id = :i and owner_id = :u").param("n", in.name().trim()).param("d", in.description().trim())
                .param("l", in.locality()).param("p", in.contactPhone()).param("i", id).param("u", Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Business");
        }
    }

    record Reply(@Size(max = 1000) String reply) {}

    @PutMapping("/reviews/{id}/reply")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reply(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Reply in) {
        String text = in.reply() == null || in.reply().isBlank() ? null : in.reply().trim();
        if (db.sql("update reviews r set seller_reply = ? from businesses b where r.id = ? and b.id = r.business_id "
                + "and b.owner_id = ? and not r.hidden").params(text, id, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Review");
        }
    }
}
