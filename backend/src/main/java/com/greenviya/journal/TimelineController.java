package com.greenviya.journal;

import com.greenviya.common.Current;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Journal entries, care records and measurements of one's own, newest first. */
@RestController
public class TimelineController {
    public record Entry(LocalDate on, String kind, String title, String detail) {}

    private final JdbcClient db;

    public TimelineController(JdbcClient db) { this.db = db; }

    @GetMapping("/api/v1/journal/timeline")
    List<Entry> timeline(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
                select entry_date as on_date, 'JOURNAL' as kind, title, left(body, 200) as detail
                  from journal_entries where user_id = :u
                union all
                select e.occurred_at::date, e.event_type, p.nickname, coalesce(e.note, '')
                  from care_events e join plants p on p.id = e.plant_id
                  join garden_members m on m.garden_id = p.garden_id and m.user_id = :u where e.user_id = :u
                union all
                select p.created_at::date, 'ADDED', p.nickname, ''
                  from plants p join garden_members m on m.garden_id = p.garden_id and m.user_id = :u
                order by 1 desc limit 200""").param("u", Current.id(jwt))
                .query((rs, n) -> new Entry(rs.getDate(1).toLocalDate(), rs.getString(2), rs.getString(3), rs.getString(4))).list();
    }
}
