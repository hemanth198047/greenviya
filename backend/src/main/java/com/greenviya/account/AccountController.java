package com.greenviya.account;

import com.greenviya.auth.AuthService;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Data export and account deletion. */
@RestController
@RequestMapping("/api/v1/account")
public class AccountController {
    record Delete(@NotBlank String password) {}

    private static final String MY_GARDENS = "select garden_id from garden_members where user_id = :u and role = 'OWNER'";
    private static final String MY_PLANTS = "select id from plants where garden_id in (" + MY_GARDENS + ")";

    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final Audit audit;
    private final com.greenviya.photo.FileStorage storage;

    public AccountController(JdbcClient db, PasswordEncoder passwords, Audit audit, com.greenviya.photo.FileStorage storage) {
        this.storage = storage;
        this.db = db;
        this.passwords = passwords;
        this.audit = audit;
    }

    /** Each section is JSON built by the database, so dates and ids export in standard form. */
    @GetMapping(value = "/export", produces = "application/json")
    ResponseEntity<String> export(@AuthenticationPrincipal Jwt jwt) {
        Map<String, String> sections = new LinkedHashMap<>();
        sections.put("account", "select email, display_name, created_at, adult_confirmed_at from users where id = :u");
        sections.put("profile", "select * from profiles where user_id = :u");
        sections.put("ownedGardens", "select * from gardens where id in (" + MY_GARDENS + ")");
        sections.put("plants", "select * from plants where garden_id in (" + MY_GARDENS + ")");
        sections.put("careEvents", "select * from care_events where user_id = :u or plant_id in (" + MY_PLANTS + ")");
        sections.put("measurements", "select * from growth_measurements where plant_id in (" + MY_PLANTS + ")");
        sections.put("harvests", "select * from harvests where plant_id in (" + MY_PLANTS + ")");
        sections.put("healthAssessments", "select * from health_assessments where plant_id in (" + MY_PLANTS + ")");
        sections.put("photos", "select id, plant_id, caption, taken_on from photos where plant_id in (" + MY_PLANTS + ")");
        sections.put("expenses", "select * from expenses where garden_id in (" + MY_GARDENS + ")");
        sections.put("soilTests", "select * from soil_tests where garden_id in (" + MY_GARDENS + ")");
        sections.put("compost", "select * from compost_batches where garden_id in (" + MY_GARDENS + ")");
        sections.put("volunteerProfile", "select * from volunteer_profiles where user_id = :u");
        sections.put("treeCare", "select * from tree_events where recorded_by = :u");
        sections.put("siteReviews", "select * from site_reviews where requested_by = :u or reviewer_id = :u");
        sections.put("publicProfile", "select public_profile, bio from users where id = :u");
        sections.put("quoteMessages", "select quote_id, body, created_at from quote_messages where sender_id = :u");
        sections.put("placePhotos", "select id, place_id, created_at from place_photos where user_id = :u");
        sections.put("topicsWritten", "select * from topics where author_id = :u");
        sections.put("messagesSent", "select recipient_id, body, created_at from direct_messages where sender_id = :u");
        sections.put("exchangeRequests", "select * from exchange_requests where requester_id = :u");
        sections.put("appointments", "select * from service_slots where booked_by = :u");
        sections.put("consultations", "select * from expert_consultations where user_id = :u");
        sections.put("tasks", "select * from tasks where user_id = :u");
        sections.put("journal", "select * from journal_entries where user_id = :u");
        sections.put("notifications", "select * from notifications where user_id = :u");
        sections.put("companionMessages", "select role, content, created_at from ai_messages where user_id = :u");

        sections.put("groupMemberships", "select group_id, role, joined_at from group_members where user_id = :u");
        sections.put("posts", "select group_id, kind, body, created_at from posts where author_id = :u");
        sections.put("comments", "select post_id, body, created_at from comments where author_id = :u");
        sections.put("follows", "select followed_id from follows where follower_id = :u");
        sections.put("blocks", "select blocked_id from blocks where blocker_id = :u");
        sections.put("observations", "select * from observations where user_id = :u");
        sections.put("identifications", "select observation_id, name from identifications where user_id = :u");
        sections.put("placesAdded", "select * from places where created_by = :u");
        sections.put("placeVisits", "select * from place_visits where user_id = :u");
        sections.put("lessonProgress", "select * from lesson_progress where user_id = :u");
        sections.put("staffRoles", "select role from staff_roles where user_id = :u");
        sections.put("quizAttempts", "select * from quiz_attempts where user_id = :u");
        sections.put("assignmentSubmissions", "select * from assignment_submissions where user_id = :u");
        sections.put("spacePhotos", "select id, created_at from space_photos where user_id = :u");

        sections.put("organizations", "select org_id, role, joined_at from org_members where user_id = :u");
        sections.put("projectRoles", "select project_id, role from project_members where user_id = :u");
        sections.put("projectUpdates", "select project_id, body, created_at from project_updates where author_id = :u");
        sections.put("volunteering", "select activity_id, status, attended, hours from signups where user_id = :u");
        sections.put("treesRegistered", "select * from trees where created_by = :u");
        sections.put("treeChecks", "select * from tree_checks where checked_by = :u");
        sections.put("impactClaims", "select project_id, claim_type, amount, period_end, method, status from impact_claims where submitted_by = :u");

        sections.put("businesses", "select * from businesses where owner_id = :u");
        sections.put("listings", "select l.* from listings l join businesses b on b.id = l.business_id where b.owner_id = :u");
        sections.put("orders", "select id, business_name, status, payment_status, total_minor, address, phone, note, created_at from orders where buyer_id = :u");
        sections.put("reviews", "select business_id, rating, body, created_at from reviews where author_id = :u");

        sections.put("gardenDesigns", "select * from garden_designs where garden_id in (" + MY_GARDENS + ")");
        sections.put("childProfiles", "select nickname, age_band from kid_profiles where user_id = :u");
        sections.put("sensorDevices", "select name, garden_id from iot_devices where garden_id in (" + MY_GARDENS + ")");

        sections.put("subscriptionPayments", "select amount_minor, status, created_at, paid_at, period_end from subscription_payments where user_id = :u");
        sections.put("challenges", "select c.title from challenge_members m join challenges c on c.id = m.challenge_id where m.user_id = :u");
        sections.put("supportRequests", "select t.subject, t.status, m.from_staff, m.body, m.created_at from support_tickets t join ticket_messages m on m.ticket_id = t.id where t.user_id = :u");

        sections.put("returnRequests", "select r.* from return_requests r join orders o on o.id = r.order_id where o.buyer_id = :u");
        sections.put("quotations", "select details, status, price_minor, quote_note, valid_until, created_at from quote_requests where buyer_id = :u");

        UUID me = Current.id(jwt);
        StringBuilder out = new StringBuilder("{");
        sections.forEach((name, query) -> {
            String rows = db.sql("select coalesce(json_agg(t), '[]')::text from (" + query + ") t")
                    .param("u", me).query(String.class).single();
            if (out.length() > 1) out.append(',');
            out.append('"').append(name).append("\":").append(rows);
        });
        audit.log(me, "DATA_EXPORT", null);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=greenviya-data.json")
                .body(out.append('}').toString());
    }

    private static final String MY_FILES = "select file_key from photos where plant_id in (" + MY_PLANTS + ") "
            + "union select file_key from garden_photos where garden_id in (" + MY_GARDENS + ") "
            + "union select file_key from space_photos where user_id = :u "
            + "union select file_key from place_photos where user_id = :u "
            + "union select file_key from post_photos where post_id in (select id from posts where author_id = :u) "
            + "union select file_key from attachments where business_id in (select id from businesses where owner_id = :u) "
            + "or listing_id in (select l.id from listings l join businesses b on b.id = l.business_id where b.owner_id = :u) "
            + "or ticket_id in (select id from support_tickets where user_id = :u)";

    /** The same data as /export plus the pictures, as one zip. */
    @GetMapping(value = "/export.zip", produces = "application/zip")
    ResponseEntity<org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody> exportZip(
            @AuthenticationPrincipal Jwt jwt) {
        String data = export(jwt).getBody();
        List<String> keys = db.sql(MY_FILES).param("u", Current.id(jwt)).query(String.class).list();
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=greenviya-data.zip")
                .body(out -> {
                    try (var zip = new java.util.zip.ZipOutputStream(out)) {
                        zip.putNextEntry(new java.util.zip.ZipEntry("data.json"));
                        zip.write(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        for (String key : keys) {
                            byte[] file;
                            try {
                                file = storage.get(key);
                            } catch (RuntimeException e) {
                                continue; // a missing file must not lose the rest of the export
                            }
                            zip.putNextEntry(new java.util.zip.ZipEntry("photos/" + key));
                            zip.write(file);
                        }
                    }
                });
    }

    private final java.util.Map<UUID, java.util.ArrayDeque<Long>> attempts = new java.util.concurrent.ConcurrentHashMap<>();

    /** Used to leave the children's mode on a shared device. Limited to five tries a minute. */
    @PostMapping("/verify-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void verifyPassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Delete d) {
        UUID me = Current.id(jwt);
        var tries = attempts.computeIfAbsent(me, k -> new java.util.ArrayDeque<>());
        synchronized (tries) {
            long now = System.currentTimeMillis();
            while (!tries.isEmpty() && now - tries.peekFirst() > 60_000) tries.pollFirst();
            if (tries.size() >= 5) throw new com.greenviya.common.ApiException(HttpStatus.TOO_MANY_REQUESTS, "Wait a minute and try again");
            tries.add(now);
        }
        AuthService.requireBcryptSafe(d.password());
        String hash = db.sql("select password_hash from users where id = ?").param(me).query(String.class).single();
        if (!passwords.matches(d.password(), hash)) throw ApiException.bad("Password is incorrect");
    }

    /** Permanently deletes the account, owned gardens and their contents. */
    @PostMapping("/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void delete(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Delete d) {
        UUID me = Current.id(jwt);
        AuthService.requireBcryptSafe(d.password());
        String hash = db.sql("select password_hash from users where id = ?").param(me).query(String.class)
                .optional().orElseThrow(() -> ApiException.notFound("Account"));
        if (!passwords.matches(d.password(), hash)) throw ApiException.bad("Password is incorrect");
        // Money and goods still in flight must be settled before either side disappears.
        boolean unsettled = db.sql("select exists(select 1 from orders o left join businesses b on b.id = o.business_id "
                + "where (b.owner_id = :u or o.buyer_id = :u) and (o.payment_status = 'REFUND_DUE' "
                + "or (o.status in ('PLACED','ACCEPTED') and (b.owner_id = :u or o.payment_status <> 'UNPAID'))))")
                .param("u", me).query(Boolean.class).single();
        if (unsettled) throw ApiException.bad("Finish or cancel your open orders and refunds first");
        db.sql("update listings l set stock = l.stock + i.quantity from order_items i join orders o on o.id = i.order_id "
                + "where o.buyer_id = ? and o.status in ('PLACED','ACCEPTED') and i.listing_id = l.id and l.stock is not null")
                .param(me).update();
        db.sql("update orders set status = 'CANCELLED' where buyer_id = ? and status in ('PLACED','ACCEPTED')").param(me).update();
        db.sql("update orders set address = null, phone = null, note = null, preferred_date = null where buyer_id = ?")
                .param(me).update();
        // A garden someone else works in passes to them; only gardens nobody else uses are deleted.
        for (UUID garden : db.sql(MY_GARDENS).param("u", me).query(UUID.class).list()) {
            db.sql("update garden_members set role = 'OWNER' where garden_id = :g and user_id = (select user_id from garden_members "
                    + "where garden_id = :g and user_id <> :u order by (role = 'EDITOR') desc limit 1)")
                    .param("g", garden).param("u", me).update();
        }
        List<UUID> owned = db.sql("select garden_id from garden_members m where user_id = :u and role = 'OWNER' and not exists("
                + "select 1 from garden_members o where o.garden_id = m.garden_id and o.user_id <> :u)")
                .param("u", me).query(UUID.class).list();
        owned.forEach(g -> db.sql("delete from gardens where id = ?").param(g).update());
        // Hand owned groups to the longest-standing moderator or member; delete groups left empty.
        List<UUID> groups = db.sql("select group_id from group_members where user_id = ? and role = 'OWNER'")
                .param(me).query(UUID.class).list();
        for (UUID group : groups) {
            var heir = db.sql("select user_id from group_members where group_id = ? and user_id <> ? "
                    + "order by (role = 'MODERATOR') desc, joined_at limit 1").params(group, me).query(UUID.class).optional();
            if (heir.isPresent()) {
                db.sql("update group_members set role = 'OWNER' where group_id = ? and user_id = ?")
                        .params(group, heir.get()).update();
            } else {
                db.sql("delete from groups where id = ?").param(group).update();
            }
        }
        handOver(me, "org_members", "org_id", "OWNER", "ADMIN", "organizations");
        handOver(me, "project_members", "project_id", "LEAD", "MANAGER", "projects");
        // Free the person's volunteer places so waiting volunteers move up.
        List<UUID> activities = db.sql("select activity_id from signups where user_id = ? and not attended and status = 'REGISTERED'")
                .param(me).query(UUID.class).list();
        db.sql("delete from signups where user_id = ?").param(me).update();
        for (UUID activity : activities) {
            db.sql("update signups set status = 'REGISTERED' where activity_id = :a and user_id = (select user_id from signups "
                    + "where activity_id = :a and status = 'WAITLISTED' order by signed_at limit 1)").param("a", activity).update();
        }
        db.sql("update shared_items set borrower_id = null where borrower_id = ?").param(me).update();
        db.sql("delete from users where id = ?").param(me).update();
        audit.log(me, "ACCOUNT_DELETED", null);
    }

    /**
     * Passes ownership to a deputy, else another member. An organization or project left with nobody is
     * deleted. Table and column names are constants above, never request data.
     */
    private void handOver(UUID me, String members, String key, String top, String deputy, String parent) {
        List<UUID> owned = db.sql("select " + key + " from " + members + " where user_id = ? and role = ?")
                .params(me, top).query(UUID.class).list();
        for (UUID id : owned) {
            var heir = db.sql("select user_id from " + members + " where " + key + " = ? and user_id <> ? "
                    + "order by (role = ?) desc limit 1").params(id, me, deputy).query(UUID.class).optional();
            if (heir.isPresent()) {
                db.sql("update " + members + " set role = ? where " + key + " = ? and user_id = ?")
                        .params(top, id, heir.get()).update();
            } else {
                db.sql("delete from " + parent + " where id = ?").param(id).update();
            }
        }
    }
}
