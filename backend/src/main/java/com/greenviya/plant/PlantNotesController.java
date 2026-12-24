package com.greenviya.plant;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * The fields a phone may edit while offline. The edit carries the version it started from; if someone else
 * has changed the plant since, it is refused with 409 and nothing is overwritten.
 */
@RestController
@RequestMapping("/api/v1/plants/{id}/notes")
public class PlantNotesController {
    public record Notes(String nickname, String locationNote, String notes, int version) {}
    record Edit(@NotBlank @Size(max = 100) String nickname, @Size(max = 200) String locationNote,
            @Size(max = 4000) String notes, int baseVersion) {}

    private final JdbcClient db;
    private final GardenAccess access;

    public PlantNotesController(JdbcClient db, GardenAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping
    Notes get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requirePlant(Current.id(jwt), id, Role.VIEWER);
        return read(id);
    }

    @PostMapping
    Notes save(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Edit in) {
        access.requirePlant(Current.id(jwt), id, Role.EDITOR);
        int saved = db.sql("update plants set nickname = ?, location_note = ?, notes = ?, version = version + 1 where id = ? and version = ?")
                .params(in.nickname().trim(), in.locationNote(), in.notes(), id, in.baseVersion()).update();
        Notes now = read(id);
        // A repeat of an edit that already arrived is not a conflict.
        if (saved == 0 && !(now.nickname().equals(in.nickname().trim())
                && java.util.Objects.equals(now.locationNote(), in.locationNote()) && java.util.Objects.equals(now.notes(), in.notes()))) {
            throw new ApiException(HttpStatus.CONFLICT, "This plant was changed somewhere else. Now: " + now.nickname()
                    + (now.notes() == null ? "" : ". Notes: " + now.notes()));
        }
        return now;
    }

    private Notes read(UUID id) {
        return db.sql("select nickname, location_note, notes, version from plants where id = ?").param(id).query(Notes.class).single();
    }
}
