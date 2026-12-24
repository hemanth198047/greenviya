package com.greenviya.task;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {
    public record Task(UUID id, UUID gardenId, String title, LocalDate dueOn, OffsetDateTime completedAt) {}
    record NewTask(@NotBlank @Size(max = 200) String title, @NotNull LocalDate dueOn, UUID gardenId) {}

    private final JdbcClient db;
    private final GardenAccess access;

    public TaskController(JdbcClient db, GardenAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping
    List<Task> list(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select id, garden_id, title, due_on, completed_at from tasks where user_id = ? "
                + "and (completed_at is null or completed_at > now() - interval '7 days') order by due_on limit 200")
                .param(Current.id(jwt)).query(Task.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewTask t) {
        if (t.gardenId() != null) access.require(Current.id(jwt), t.gardenId(), GardenAccess.Role.VIEWER);
        db.sql("insert into tasks(user_id, garden_id, title, due_on) values (?,?,?,?)")
                .params(Current.id(jwt), t.gardenId(), t.title().trim(), t.dueOn()).update();
    }

    @PostMapping("/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        int n = db.sql("update tasks set completed_at = coalesce(completed_at, now()) where id = ? and user_id = ?")
                .params(id, Current.id(jwt)).update();
        if (n == 0) throw ApiException.notFound("Task");
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (db.sql("delete from tasks where id = ? and user_id = ?").params(id, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Task");
        }
    }
}
