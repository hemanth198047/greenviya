package com.greenviya.engage;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.common.UserClock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Badges and opt-in challenges. No streaks, rankings or penalties. */
@RestController
@RequestMapping("/api/v1")
public class EngageController {
    public record Badge(String title, String description, int progress, int target) {}
    public record Challenge(UUID id, String title, String description, String metric, int target, LocalDate startsOn,
            LocalDate endsOn, boolean joined, int progress) {}

    private final JdbcClient db;
    private final UserClock clock;

    public EngageController(JdbcClient db, UserClock clock) {
        this.db = db;
        this.clock = clock;
    }

    @GetMapping("/badges")
    List<Badge> badges(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        int plants = count("select count(*) from plants p join garden_members m on m.garden_id = p.garden_id where m.user_id = ?", me);
        int care = count("select count(*) from care_events where user_id = ?", me);
        int journal = count("select count(*) from journal_entries where user_id = ?", me);
        int seen = count("select count(*) from observations where user_id = ?", me);
        return List.of(badge("First plant", "Add a plant to a garden", plants, 1),
                badge("Green collection", "Look after ten plants", plants, 10),
                badge("Caring hands", "Record ten acts of care", care, 10),
                badge("Season of care", "Record one hundred acts of care", care, 100),
                badge("Notebook", "Write five journal entries", journal, 5),
                badge("Keen eye", "Record ten observations", seen, 10));
    }

    private static Badge badge(String title, String description, int progress, int target) {
        return new Badge(title, description, Math.min(progress, target), target);
    }

    private int count(String sql, UUID user) { return db.sql(sql).param(user).query(Integer.class).single(); }

    @GetMapping("/challenges")
    List<Challenge> challenges(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        String zone = clock.zone(me).getId();
        return db.sql("""
                select c.id, c.title, c.description, c.metric, c.target, c.starts_on, c.ends_on,
                  m.user_id is not null as joined,
                  case when m.user_id is null then 0 else least(c.target, (case c.metric
                    when 'CARE' then (select count(*) from care_events e where e.user_id = :me
                        and (e.occurred_at at time zone :zone)::date between c.starts_on and c.ends_on)
                    when 'JOURNAL' then (select count(*) from journal_entries j where j.user_id = :me
                        and j.entry_date between c.starts_on and c.ends_on)
                    else (select count(*) from observations o where o.user_id = :me
                        and (o.observed_at at time zone :zone)::date between c.starts_on and c.ends_on) end))::int end as progress
                from challenges c left join challenge_members m on m.challenge_id = c.id and m.user_id = :me
                where c.ends_on >= :today - 30 order by c.starts_on, c.title""")
                .param("me", me).param("zone", zone).param("today", clock.today(me)).query(Challenge.class).list();
    }

    @PutMapping("/challenges/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void join(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (!db.sql("select exists(select 1 from challenges where id = ?)").param(id).query(Boolean.class).single()) {
            throw ApiException.notFound("Challenge");
        }
        db.sql("insert into challenge_members(challenge_id, user_id) values (?,?) on conflict do nothing")
                .params(id, Current.id(jwt)).update();
    }

    @DeleteMapping("/challenges/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leave(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("delete from challenge_members where challenge_id = ? and user_id = ?").params(id, Current.id(jwt)).update();
    }
}
