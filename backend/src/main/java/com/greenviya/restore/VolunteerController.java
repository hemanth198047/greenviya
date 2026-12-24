package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Volunteer opportunities with capacity and waitlist, attendance, hours and participation records. */
@AdultOnly
@RestController
@RequestMapping("/api/v1")
public class VolunteerController {
    public record Activity(UUID id, String title, OffsetDateTime startsAt, String meetingPoint, String safetyNotes,
            int capacity, int registered, String myStatus) {}
    public record Volunteer(UUID userId, String displayName, String status, boolean attended, Double hours) {}
    public record Participation(UUID activityId, String project, String activity, OffsetDateTime startsAt,
            String name, double hours) {}
    record Input(@NotBlank @Size(max = 120) String title, @NotNull @Future OffsetDateTime startsAt,
            @Size(max = 200) String meetingPoint, @Size(max = 1000) String safetyNotes, @Min(1) @Max(5000) int capacity) {}
    record Attendance(@Positive @DecimalMax("24") double hours) {}

    private final JdbcClient db;
    private final ProjectAccess access;

    public VolunteerController(JdbcClient db, ProjectAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping("/projects/{projectId}/activities")
    List<Activity> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        return db.sql("""
                select a.id, a.title, a.starts_at,
                  case when :in or s.status = 'REGISTERED' then a.meeting_point end as meeting_point,
                  a.safety_notes, a.capacity,
                  (select count(*) from signups x where x.activity_id = a.id and x.status = 'REGISTERED') as registered,
                  s.status as my_status
                from activities a left join signups s on s.activity_id = a.id and s.user_id = :u
                where a.project_id = :p order by a.starts_at desc""")
                .param("u", me).param("p", projectId).param("in", access.insider(me, projectId))
                .query(Activity.class).list();
    }

    @PostMapping("/projects/{projectId}/activities")
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @Valid @RequestBody Input in) {
        access.requireManager(Current.id(jwt), projectId);
        db.sql("insert into activities(project_id, title, starts_at, meeting_point, safety_notes, capacity) values (?,?,?,?,?,?)")
                .params(projectId, in.title().trim(), in.startsAt(), in.meetingPoint(), in.safetyNotes(), in.capacity())
                .update();
    }

    /** Locks the activity row so two people cannot take the last place. */
    private UUID lock(UUID activityId) {
        return db.sql("select project_id from activities where id = ? for update").param(activityId)
                .query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Activity"));
    }

    @PutMapping("/activities/{id}/signup")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void join(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, lock(id));
        boolean open = db.sql("select starts_at > now() from activities where id = ?").param(id)
                .query(Boolean.class).single();
        if (!open) throw ApiException.bad("This activity has already started");
        db.sql("""
                insert into signups(activity_id, user_id, status) select :a, :u,
                  case when (select count(*) from signups where activity_id = :a and status = 'REGISTERED')
                            < (select capacity from activities where id = :a) then 'REGISTERED' else 'WAITLISTED' end
                on conflict do nothing""").param("a", id).param("u", me).update();
    }

    /** Leaving frees a place for the longest-waiting person. */
    @DeleteMapping("/activities/{id}/signup")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        lock(id);
        if (db.sql("delete from signups where activity_id = ? and user_id = ? and not attended")
                .params(id, Current.id(jwt)).update() == 0) throw ApiException.bad("There is no signup to cancel");
        db.sql("""
                update signups set status = 'REGISTERED' where activity_id = :a and user_id in (
                  select user_id from signups where activity_id = :a and status = 'WAITLISTED' order by signed_at
                  limit greatest(0, (select capacity from activities where id = :a)
                       - (select count(*) from signups where activity_id = :a and status = 'REGISTERED')))""")
                .param("a", id).update();
    }

    @GetMapping("/activities/{id}/volunteers")
    List<Volunteer> volunteers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requireManager(Current.id(jwt), projectOf(id));
        return db.sql("select u.id as user_id, u.display_name, s.status, s.attended, s.hours from signups s "
                + "join users u on u.id = s.user_id where s.activity_id = ? order by s.signed_at")
                .param(id).query(Volunteer.class).list();
    }

    private UUID projectOf(UUID activityId) {
        return db.sql("select project_id from activities where id = ?").param(activityId).query(UUID.class)
                .optional().orElseThrow(() -> ApiException.notFound("Activity"));
    }

    /** Recorded by a manager after the activity starts. Managers cannot record their own hours. */
    @PutMapping("/activities/{id}/attendance/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void attendance(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID userId,
            @Valid @RequestBody Attendance in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectOf(id));
        if (me.equals(userId)) throw ApiException.bad("Another manager has to record your hours");
        if (db.sql("update signups s set attended = true, hours = ? from activities a where a.id = s.activity_id "
                + "and s.activity_id = ? and s.user_id = ? and s.status = 'REGISTERED' and a.starts_at <= now()")
                .params(in.hours(), id, userId).update() == 0) {
            throw ApiException.bad("Attendance can be recorded for registered volunteers once the activity starts");
        }
    }

    /** The viewer's own attended activities, used for the participation certificate. */
    @GetMapping("/volunteering")
    List<Participation> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select a.id as activity_id, p.name as project, a.title as activity, a.starts_at, "
                + "u.display_name as name, s.hours from signups s join activities a on a.id = s.activity_id "
                + "join projects p on p.id = a.project_id join users u on u.id = s.user_id "
                + "where s.user_id = ? and s.attended order by a.starts_at desc")
                .param(Current.id(jwt)).query(Participation.class).list();
    }
}
