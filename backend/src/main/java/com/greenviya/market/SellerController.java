package com.greenviya.market;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Seller location, qualifications, figures, appointment times, and restricted species. */
@AdultOnly
@RestController
@RequestMapping("/api/v1")
public class SellerController {
    record Place(@DecimalMin("-90") @DecimalMax("90") Double latitude, @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Size(max = 300) String qualification) {}
    record Verify(boolean verified) {}
    record NewSlot(@NotNull @Future OffsetDateTime startsAt, @Min(15) @Max(480) int minutes) {}
    record Book(@Size(max = 500) String note) {}
    record Restrict(@NotBlank @Size(max = 80) String term, @NotBlank @Size(max = 300) String reason) {}
    public record Profile(String qualification, boolean verified) {}
    public record Nearby(UUID id, String name, String kind, String locality, double distanceKm) {}
    public record Top(String title, long quantity, long totalMinor) {}
    public record Figures(long orders, long completed, long revenueMinor, long commissionMinor, List<Top> top) {}
    public record Slot(UUID id, OffsetDateTime startsAt, int minutes, boolean taken, boolean mine, String bookedBy,
            String note) {}
    public record Restricted(String term, String reason) {}
    public record Unverified(UUID id, String name, String qualification) {}

    private final JdbcClient db;
    private final Audit audit;
    private final NotificationService notifications;

    private final com.greenviya.common.Extensions extensions;

    public SellerController(JdbcClient db, Audit audit, NotificationService notifications, com.greenviya.common.Extensions extensions) {
        this.extensions = extensions;
        this.db = db;
        this.audit = audit;
        this.notifications = notifications;
    }

    private void owner(UUID me, UUID businessId) {
        if (!db.sql("select exists(select 1 from businesses where id = ? and owner_id = ?)").params(businessId, me)
                .query(Boolean.class).single()) {
            throw ApiException.notFound("Business");
        }
    }

    /** Changing the stated qualification removes the verified mark. */
    @PutMapping("/market/businesses/{id}/profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void place(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Place in) {
        owner(Current.id(jwt), id);
        db.sql("update businesses set latitude = coalesce(?, latitude), longitude = coalesce(?, longitude), "
                + "qualification_verified = qualification_verified and qualification is not distinct from coalesce(?, qualification), "
                + "qualification = coalesce(?, qualification) where id = ?")
                .params(in.latitude(), in.longitude(), in.qualification(), in.qualification(), id).update();
    }

    @GetMapping("/market/businesses/{id}/profile")
    Profile profile(@PathVariable UUID id) {
        return db.sql("select qualification, qualification_verified as verified from businesses where id = ? and status = 'APPROVED'")
                .param(id).query(Profile.class).optional().orElse(new Profile(null, false));
    }

    @AdminOnly
    @GetMapping("/admin/qualifications")
    List<Unverified> unverified() {
        return db.sql("select id, name, qualification from businesses where coalesce(qualification, '') <> '' "
                + "and not qualification_verified order by name").query(Unverified.class).list();
    }

    @AdminOnly
    @PutMapping("/admin/qualifications/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verify(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Verify in) {
        db.sql("update businesses set qualification_verified = ? where id = ?").params(in.verified(), id).update();
        audit.log(Current.id(jwt), "QUALIFICATION_" + in.verified(), id.toString());
    }

    @GetMapping("/market/nearby")
    List<Nearby> nearby(@RequestParam double lat, @RequestParam double lon,
            @RequestParam(defaultValue = "25") double radiusKm) {
        if (extensions.postgis()) {
            // Same answer as below, using the spatial index.
            return db.sql("""
                    with here as (select st_setsrid(st_makepoint(:lon, :lat), 4326)::geography as g)
                    select id, name, kind, locality,
                      st_distance(st_setsrid(st_makepoint(longitude, latitude), 4326)::geography, here.g) / 1000 as distance_km
                    from businesses, here where status = 'APPROVED' and latitude is not null and longitude is not null
                      and st_dwithin(st_setsrid(st_makepoint(longitude, latitude), 4326)::geography, here.g, :r * 1000)
                    order by distance_km limit 50""")
                    .param("lat", lat).param("lon", lon).param("r", radiusKm).query(Nearby.class).list();
        }
        return db.sql("""
                select * from (select id, name, kind, locality, 12742 * asin(least(1, sqrt(
                    power(sin(radians(latitude - :lat) / 2), 2) + cos(radians(:lat)) * cos(radians(latitude))
                    * power(sin(radians(longitude - :lon) / 2), 2)))) as distance_km
                  from businesses where status = 'APPROVED' and latitude is not null and longitude is not null) x
                where distance_km <= :r order by distance_km limit 50""")
                .param("lat", lat).param("lon", lon).param("r", radiusKm).query(Nearby.class).list();
    }

    @GetMapping("/market/businesses/{id}/figures")
    Figures figures(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        owner(Current.id(jwt), id);
        var top = db.sql("select i.title, sum(i.quantity) as quantity, sum(i.unit_price_minor * i.quantity) as total_minor "
                + "from order_items i join orders o on o.id = i.order_id where o.business_id = ? and o.status = 'COMPLETED' "
                + "group by i.title order by 3 desc limit 10").param(id).query(Top.class).list();
        return new Figures(one("select count(*) from orders where business_id = ?", id),
                one("select count(*) from orders where business_id = ? and status = 'COMPLETED'", id),
                one("select coalesce(sum(total_minor), 0) from orders where business_id = ? and status = 'COMPLETED'", id),
                one("select coalesce(sum(commission_minor), 0) from orders where business_id = ?", id), top);
    }

    private long one(String sql, UUID id) { return db.sql(sql).param(id).query(Long.class).single(); }

    @GetMapping("/market/businesses/{id}/slots")
    List<Slot> slots(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return db.sql("select s.id, s.starts_at, s.minutes, s.booked_by is not null as taken, "
                + "coalesce(s.booked_by = :me, false) as mine, case when b.owner_id = :me then u.display_name end as booked_by, "
                + "case when b.owner_id = :me or s.booked_by = :me then s.note end as note "
                + "from service_slots s join businesses b on b.id = s.business_id left join users u on u.id = s.booked_by "
                + "where b.id = :b and (b.status = 'APPROVED' or b.owner_id = :me) and s.starts_at > now() order by s.starts_at")
                .param("me", Current.id(jwt)).param("b", id).query(Slot.class).list();
    }

    @PostMapping("/market/businesses/{id}/slots")
    @ResponseStatus(HttpStatus.CREATED)
    void addSlot(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewSlot in) {
        owner(Current.id(jwt), id);
        db.sql("insert into service_slots(business_id, starts_at, minutes) values (?,?,?)")
                .params(id, in.startsAt(), in.minutes()).update();
    }

    @PostMapping("/market/slots/{slotId}/booking")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void book(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID slotId, @Valid @RequestBody Book in) {
        UUID me = Current.id(jwt);
        record Booked(UUID ownerId, String name) {}
        Booked b = db.sql("update service_slots s set booked_by = ?, note = ? from businesses b where b.id = s.business_id "
                + "and s.id = ? and s.booked_by is null and s.starts_at > now() and b.status = 'APPROVED' and b.owner_id <> ? "
                + "returning b.owner_id, b.name").params(me, in.note(), slotId, me).query(Booked.class).optional()
                .orElseThrow(() -> ApiException.bad("This time is not available"));
        notifications.add(b.ownerId(), "APPOINTMENT", "New appointment", "A time was booked with " + b.name(),
                "slot:" + slotId + ":" + me);
    }

    @DeleteMapping("/market/slots/{slotId}/booking")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID slotId) {
        if (db.sql("update service_slots set booked_by = null, note = null where id = ? and booked_by = ?")
                .params(slotId, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Booking");
        }
    }

    @AdminOnly
    @GetMapping("/admin/restricted-species")
    List<Restricted> restricted() {
        return db.sql("select term, reason from restricted_taxa order by term").query(Restricted.class).list();
    }

    @AdminOnly
    @PostMapping("/admin/restricted-species")
    @ResponseStatus(HttpStatus.CREATED)
    void restrict(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Restrict in) {
        db.sql("insert into restricted_taxa(term, reason) values (lower(?), ?) on conflict (term) do update set reason = excluded.reason")
                .params(in.term().trim(), in.reason()).update();
        audit.log(Current.id(jwt), "RESTRICT_SPECIES", in.term());
    }
}
