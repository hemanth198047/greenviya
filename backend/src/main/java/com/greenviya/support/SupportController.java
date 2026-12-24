package com.greenviya.support;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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

@RestController
@RequestMapping("/api/v1")
public class SupportController {
    public record Ticket(UUID id, String subject, String status, OffsetDateTime updatedAt) {}
    public record Message(boolean fromStaff, String body, OffsetDateTime createdAt) {}
    record NewTicket(@NotBlank @Size(max = 120) String subject, @NotBlank @Size(max = 3000) String body) {}
    record Reply(@NotBlank @Size(max = 3000) String body) {}

    private static final String SELECT = "select id, subject, status, updated_at from support_tickets ";
    private final JdbcClient db;
    private final NotificationService notifications;
    private final Audit audit;

    public SupportController(JdbcClient db, NotificationService notifications, Audit audit) {
        this.db = db;
        this.notifications = notifications;
        this.audit = audit;
    }

    @GetMapping("/support")
    List<Ticket> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql(SELECT + "where user_id = ? order by updated_at desc limit 50").param(Current.id(jwt))
                .query(Ticket.class).list();
    }

    @PostMapping("/support")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewTicket in) {
        UUID me = Current.id(jwt);
        if (db.sql("select count(*) from support_tickets where user_id = ? and status <> 'CLOSED'").param(me)
                .query(Integer.class).single() >= 5) {
            throw ApiException.bad("You have five open requests. Add to one of those instead.");
        }
        UUID id = db.sql("insert into support_tickets(user_id, subject) values (?,?) returning id")
                .params(me, in.subject().trim()).query(UUID.class).single();
        add(id, false, in.body());
    }

    @GetMapping("/support/{id}")
    List<Message> read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        owned(jwt, id);
        return messages(id);
    }

    @PostMapping("/support/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    void more(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Reply in) {
        owned(jwt, id);
        if (messages(id).size() >= 100) throw ApiException.bad("This conversation is full");
        add(id, false, in.body());
        db.sql("update support_tickets set status = 'OPEN', updated_at = now() where id = ?").param(id).update();
    }

    @AdminOnly("SUPPORT")
    @GetMapping("/admin/support")
    List<Ticket> queue() {
        return db.sql(SELECT + "where status = 'OPEN' order by updated_at limit 200").query(Ticket.class).list();
    }

    @AdminOnly("SUPPORT")
    @GetMapping("/admin/support/{id}")
    List<Message> adminRead(@PathVariable UUID id) { return messages(id); }

    @AdminOnly("SUPPORT")
    @PostMapping("/admin/support/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    void answer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Reply in,
            @RequestParam(defaultValue = "false") boolean close) {
        var owner = db.sql("select user_id from support_tickets where id = ?").param(id).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.notFound("Request"));
        add(id, true, in.body());
        db.sql("update support_tickets set status = ?, updated_at = now() where id = ?")
                .params(close ? "CLOSED" : "ANSWERED", id).update();
        notifications.add(owner, "SUPPORT", "Support replied", "Open Help to read the reply.",
                "support:" + id + ":" + System.currentTimeMillis());
        audit.log(Current.id(jwt), "SUPPORT_REPLY", id.toString());
    }

    private void owned(Jwt jwt, UUID id) {
        if (!db.sql("select exists(select 1 from support_tickets where id = ? and user_id = ?)")
                .params(id, Current.id(jwt)).query(Boolean.class).single()) throw ApiException.notFound("Request");
    }

    private void add(UUID ticket, boolean staff, String body) {
        db.sql("insert into ticket_messages(ticket_id, from_staff, body) values (?,?,?)")
                .params(ticket, staff, body.trim()).update();
    }

    private List<Message> messages(UUID id) {
        return db.sql("select from_staff, body, created_at from ticket_messages where ticket_id = ? order by created_at")
                .param(id).query(Message.class).list();
    }
}
