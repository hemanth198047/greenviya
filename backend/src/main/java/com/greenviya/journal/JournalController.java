package com.greenviya.journal;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Journal entries are private to their author. */
@RestController
@RequestMapping("/api/v1/journal")
public class JournalController {
    public record Entry(UUID id, UUID gardenId, UUID plantId, LocalDate entryDate, String title, String body,
            String tags) {}
    record Input(UUID gardenId, UUID plantId, @NotNull LocalDate entryDate, @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 10000) String body, @Size(max = 300) String tags, @Size(max = 64) String clientRef) {}

    private final JdbcClient db;
    private final GardenAccess access;

    public JournalController(JdbcClient db, GardenAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping
    List<Entry> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String q) {
        String like = "%" + q.trim().toLowerCase() + "%";
        return db.sql("""
                select id, garden_id, plant_id, entry_date, title, body, tags from journal_entries
                where user_id = ? and (lower(title) like ? or lower(body) like ? or lower(tags) like ?)
                order by entry_date desc, created_at desc limit 200""")
                .params(Current.id(jwt), like, like, like).query(Entry.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        if (in.gardenId() != null) access.require(me, in.gardenId(), GardenAccess.Role.VIEWER);
        if (in.plantId() != null) access.requirePlant(me, in.plantId(), GardenAccess.Role.VIEWER);
        db.sql("insert into journal_entries(user_id, garden_id, plant_id, entry_date, title, body, tags, client_ref) "
                + "values (?,?,?,?,?,?,?,?) on conflict (user_id, client_ref) do nothing")
                .params(me, in.gardenId(), in.plantId(), in.entryDate(), in.title(), in.body(),
                        in.tags() == null ? "" : in.tags(), in.clientRef())
                .update();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (db.sql("delete from journal_entries where id = ? and user_id = ?").params(id, Current.id(jwt))
                .update() == 0) {
            throw ApiException.notFound("Entry");
        }
    }
}
