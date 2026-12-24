package com.greenviya.garden;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Goals shared by everyone in a garden, such as a family. */
@RestController
@RequestMapping("/api/v1/gardens/{gardenId}/goals")
public class GoalController {
    record NewGoal(@NotBlank @Size(max = 150) String title, @Min(1) @Max(100000) int target, LocalDate dueOn) {}
    record Step(@Min(-1000) @Max(1000) int by) {}
    public record Goal(UUID id, String title, int target, int progress, LocalDate dueOn) {}

    private final JdbcClient db;
    private final GardenAccess access;

    public GoalController(JdbcClient db, GardenAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping
    List<Goal> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql("select id, title, target, progress, due_on from garden_goals where garden_id = ? order by due_on nulls last, title")
                .param(gardenId).query(Goal.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void add(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewGoal g) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into garden_goals(garden_id, title, target, due_on) values (?,?,?,?)")
                .params(gardenId, g.title(), g.target(), g.dueOn()).update();
    }

    record At(@Min(0) @Max(100000) int value) {}

    /** Sets the number reached. Sending it twice is harmless, which offline use needs. */
    @PutMapping("/{id}/progress")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reached(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id, @Valid @RequestBody At in) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        if (db.sql("update garden_goals set progress = least(target, ?) where id = ? and garden_id = ?")
                .params(in.value(), id, gardenId).update() == 0) {
            throw ApiException.notFound("Goal");
        }
    }

    @PostMapping("/{id}/progress")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void progress(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id,
            @Valid @RequestBody Step s) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        if (db.sql("update garden_goals set progress = greatest(0, least(target, progress + ?)) where id = ? and garden_id = ?")
                .params(s.by(), id, gardenId).update() == 0) {
            throw ApiException.notFound("Goal");
        }
    }
}
