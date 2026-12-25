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
import java.util.Map;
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
    public record Profile(@NotNull @Size(max = 300) String skills, @NotNull @Size(max = 300) String availability,
            @NotNull @Size(max = 120) String locality) {}
    public record Job(UUID id, String title, String equipment, UUID assigneeId, String assignee, boolean done) {}
    record NewJob(@NotBlank @Size(max = 160) String title, @Size(max = 300) String equipment) {}
    record Assign(UUID userId) {}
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

    public record Match(UUID activityId, UUID projectId, String project, String activity, OffsetDateTime startsAt,
            String locality, int score) {}

    /** Open activities of public projects, ordered by how well place and skills fit the saved profile. */
    @GetMapping("/volunteering/matches")
    List<Match> matches(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
                select a.id as activity_id, p.id as project_id, p.name as project, a.title as activity, a.starts_at,
                  p.locality,
                  ((case when coalesce(v.locality, '') <> '' and strpos(lower(coalesce(p.locality, '')), lower(v.locality)) > 0
                      then 3 else 0 end)
                   + (select count(*) from regexp_split_to_table(lower(coalesce(v.skills, '')), '[,;]+') w
                      where length(trim(w)) > 2 and strpos(lower(a.title || ' ' || p.name || ' ' || p.goal), trim(w)) > 0))::int
                     as score
                from activities a join projects p on p.id = a.project_id and p.visibility = 'PUBLIC'
                left join volunteer_profiles v on v.user_id = :u
                where a.starts_at > now()
                  and (select count(*) from signups s where s.activity_id = a.id and s.status = 'REGISTERED') < a.capacity
                  and not exists(select 1 from signups s where s.activity_id = a.id and s.user_id = :u)
                order by score desc, a.starts_at limit 20""")
                .param("u", Current.id(jwt)).query(Match.class).list();
    }

    @GetMapping("/volunteer-profile")
    Profile profile(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select skills, availability, locality from volunteer_profiles where user_id = ?")
                .param(Current.id(jwt)).query(Profile.class).optional().orElse(new Profile("", "", ""));
    }

    /** Shown to managers of projects the volunteer signs up for, and to nobody else. */
    @PutMapping("/volunteer-profile")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void saveProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Profile in) {
        db.sql("insert into volunteer_profiles(user_id, skills, availability, locality) values (?,?,?,?) on conflict (user_id) "
                + "do update set skills = excluded.skills, availability = excluded.availability, locality = excluded.locality")
                .params(Current.id(jwt), in.skills().trim(), in.availability().trim(), in.locality().trim()).update();
    }

    @GetMapping("/activities/{id}/volunteer-profiles")
    List<Map<String, Object>> profiles(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requireManager(Current.id(jwt), projectOf(id));
        return db.sql("select s.user_id as \"userId\", p.skills, p.availability, p.locality from signups s "
                + "join volunteer_profiles p on p.user_id = s.user_id where s.activity_id = ?").param(id).query().listOfRows();
    }

    /** The team and registered volunteers see the job list. */
    @GetMapping("/activities/{id}/jobs")
    List<Job> jobs(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireInvolved(Current.id(jwt), id);
        return db.sql("select j.id, j.title, j.equipment, j.assignee_id, u.display_name as assignee, j.done "
                + "from activity_tasks j left join users u on u.id = j.assignee_id where j.activity_id = ? order by j.title")
                .param(id).query(Job.class).list();
    }

    private boolean manages(UUID userId, UUID projectId) {
        String role = access.role(userId, projectId);
        return "LEAD".equals(role) || "MANAGER".equals(role);
    }

    private boolean registered(UUID userId, UUID activityId) {
        return db.sql("select exists(select 1 from signups where activity_id = ? and user_id = ? and status = 'REGISTERED')")
                .params(activityId, userId).query(Boolean.class).single();
    }

    private void requireInvolved(UUID me, UUID activityId) {
        UUID project = projectOf(activityId);
        access.requireReadable(me, project);
        if (!manages(me, project) && !registered(me, activityId)) throw ApiException.forbidden();
    }

    @PostMapping("/activities/{id}/jobs")
    @ResponseStatus(HttpStatus.CREATED)
    void addJob(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewJob in) {
        access.requireManager(Current.id(jwt), projectOf(id));
        db.sql("insert into activity_tasks(activity_id, title, equipment) values (?,?,?)")
                .params(id, in.title().trim(), in.equipment()).update();
    }

    /** A volunteer may take a free job or give up their own. A manager may give it to anyone registered. */
    @PutMapping("/activities/{id}/jobs/{jobId}/assignee")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void assign(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID jobId, @RequestBody Assign in) {
        UUID me = Current.id(jwt);
        requireInvolved(me, id);
        boolean manager = manages(me, projectOf(id));
        UUID current = db.sql("select assignee_id from activity_tasks where id = ? and activity_id = ?").params(jobId, id)
                .query((rs, n) -> java.util.Optional.ofNullable(rs.getObject(1, UUID.class))).optional()
                .orElseThrow(() -> ApiException.notFound("Job")).orElse(null);
        if (!manager && !((in.userId() == null && me.equals(current)) || (me.equals(in.userId()) && current == null))) {
            throw ApiException.forbidden();
        }
        if (in.userId() != null && !registered(in.userId(), id) && !manages(in.userId(), projectOf(id))) {
            throw ApiException.bad("Only registered volunteers and managers can take a job");
        }
        db.sql("update activity_tasks set assignee_id = ? where id = ?").params(in.userId(), jobId).update();
    }

    @PostMapping("/activities/{id}/jobs/{jobId}/done")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void done(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID jobId) {
        UUID me = Current.id(jwt);
        requireInvolved(me, id);
        if (db.sql("update activity_tasks set done = true where id = ? and activity_id = ? and (assignee_id = ? or ?)")
                .params(jobId, id, me, manages(me, projectOf(id))).update() == 0) throw ApiException.forbidden();
    }
}
