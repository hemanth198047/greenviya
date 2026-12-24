package com.greenviya.health;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Where named experts answer plant questions. They see the question and the species, not the owner. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/consultations")
public class ExpertDeskController {
    record Answer(@NotBlank @Size(max = 4000) String answer) {}
    public record Open(UUID id, String question, String species, Double containerLitres, String sunlight,
            OffsetDateTime createdAt) {}

    private final JdbcClient db;
    private final NotificationService notifications;

    public ExpertDeskController(JdbcClient db, NotificationService notifications) {
        this.db = db;
        this.notifications = notifications;
    }

    private void expert(UUID me) {
        if (!db.sql("select coalesce(expert_field, '') <> '' from users where id = ?").param(me)
                .query(Boolean.class).single()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only listed experts can do this");
        }
    }

    @GetMapping("/open")
    List<Open> open(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        expert(me);
        return db.sql("select c.id, c.question, coalesce(s.scientific_name, 'Species not set') as species, "
                + "p.container_litres, g.sunlight, c.created_at from expert_consultations c "
                + "join plants p on p.id = c.plant_id join gardens g on g.id = p.garden_id "
                + "left join species s on s.id = p.species_id where c.answer is null and c.user_id <> ? "
                + "order by c.created_at limit 50").param(me).query(Open.class).list();
    }

    @PostMapping("/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Answer in) {
        UUID me = Current.id(jwt);
        expert(me);
        UUID asker = db.sql("update expert_consultations set answer = ?, expert_id = ?, answered_at = now() "
                + "where id = ? and answer is null and user_id <> ? returning user_id")
                .params(in.answer().trim(), me, id, me).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.bad("This question is no longer open"));
        notifications.add(asker, "PLANT_CARE", "An expert answered", "Open the plant to read the answer.",
                "consult:" + id);
    }
}
