package com.greenviya.community;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.common.UserClock;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Challenges a group does together. Only people who join are counted, and only the total is shown. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/groups/{groupId}/challenges")
public class GroupChallengeController {
    public record Challenge(UUID id, String title, String metric, int target, LocalDate startsOn, LocalDate endsOn,
            int members, boolean joined, int total, int mine) {}
    record Input(@NotBlank @Size(max = 120) String title, @NotNull @Pattern(regexp = "CARE|JOURNAL|OBSERVATION") String metric,
            @Min(1) @Max(100000) int target, @NotNull LocalDate startsOn, @NotNull LocalDate endsOn) {}

    private final JdbcClient db;
    private final GroupAccess access;
    private final UserClock clock;

    public GroupChallengeController(JdbcClient db, GroupAccess access, UserClock clock) {
        this.db = db;
        this.access = access;
        this.clock = clock;
    }

    private static String count(String who) {
        return "(case c.metric when 'CARE' then (select count(*) from care_events e where e.user_id = " + who
                + " and (e.occurred_at at time zone :zone)::date between c.starts_on and c.ends_on) "
                + "when 'JOURNAL' then (select count(*) from journal_entries j where j.user_id = " + who
                + " and j.entry_date between c.starts_on and c.ends_on) "
                + "else (select count(*) from observations o where o.user_id = " + who
                + " and (o.observed_at at time zone :zone)::date between c.starts_on and c.ends_on) end)";
    }

    @GetMapping
    List<Challenge> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId) {
        UUID me = Current.id(jwt);
        access.require(me, groupId, GroupAccess.Role.MEMBER);
        return db.sql("select c.id, c.title, c.metric, c.target, c.starts_on, c.ends_on, "
                + "(select count(*) from group_challenge_members m where m.challenge_id = c.id)::int as members, "
                + "exists(select 1 from group_challenge_members m where m.challenge_id = c.id and m.user_id = :me) as joined, "
                + "coalesce((select sum(" + count("m.user_id") + ") from group_challenge_members m where m.challenge_id = c.id), 0)::int as total, "
                + "(case when exists(select 1 from group_challenge_members m where m.challenge_id = c.id and m.user_id = :me) then "
                + count(":me") + " else 0 end)::int as mine from group_challenges c where c.group_id = :g "
                + "order by c.ends_on desc limit 30").param("me", me).param("g", groupId)
                .param("zone", clock.zone(me).getId()).query(Challenge.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody Input in) {
        access.require(Current.id(jwt), groupId, GroupAccess.Role.MODERATOR);
        if (in.endsOn().isBefore(in.startsOn())) throw ApiException.bad("The end date is before the start date");
        db.sql("insert into group_challenges(group_id, title, metric, target, starts_on, ends_on) values (?,?,?,?,?,?)")
                .params(groupId, in.title().trim(), in.metric(), in.target(), in.startsOn(), in.endsOn()).update();
    }

    @PutMapping("/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void join(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id) {
        UUID me = find(jwt, groupId, id);
        db.sql("insert into group_challenge_members(challenge_id, user_id) values (?,?) on conflict do nothing")
                .params(id, me).update();
    }

    @DeleteMapping("/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id) {
        db.sql("delete from group_challenge_members where challenge_id = ? and user_id = ?")
                .params(id, find(jwt, groupId, id)).update();
    }

    private UUID find(Jwt jwt, UUID groupId, UUID id) {
        UUID me = Current.id(jwt);
        access.require(me, groupId, GroupAccess.Role.MEMBER);
        if (!db.sql("select exists(select 1 from group_challenges where id = ? and group_id = ?)").params(id, groupId)
                .query(Boolean.class).single()) {
            throw ApiException.notFound("Challenge");
        }
        return me;
    }
}
