package com.greenviya.dashboard;

import com.greenviya.common.Current;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The parts of Home that are about other people and learning. */
@RestController
public class HomeController {
    public record Item(UUID id, String title, String detail) {}
    public record Feed(List<Item> community, List<Item> projects, List<Item> learning) {}

    private final JdbcClient db;

    public HomeController(JdbcClient db) { this.db = db; }

    @GetMapping("/api/v1/home/feed")
    Feed feed(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        boolean adult = db.sql("select adult_confirmed_at is not null from users where id = ?").param(me).query(Boolean.class).single();
        List<Item> community = !adult ? List.of() : db.sql("""
                select g.id, g.name as title, left(p.body, 140) as detail from posts p join groups g on g.id = p.group_id
                join group_members m on m.group_id = g.id and m.user_id = ?
                where not p.hidden and p.author_id <> m.user_id
                  and not exists (select 1 from blocks b where b.blocker_id = m.user_id and b.blocked_id = p.author_id)
                order by p.created_at desc limit 3""").param(me).query(Item.class).list();
        // "Nearby" is a match of the written place name; projects without one are listed after.
        List<Item> projects = !adult ? List.of() : db.sql("""
                select p.id, p.name as title, coalesce(p.locality, '') as detail from projects p, profiles me
                where me.user_id = ? and p.visibility = 'PUBLIC' and p.status <> 'COMPLETED'
                order by coalesce(me.location_name <> '' and p.locality ilike '%' || me.location_name || '%', false) desc,
                  p.created_at desc limit 3""").param(me).query(Item.class).list();
        List<Item> learning = db.sql("""
                select c.id, c.title, count(p.lesson_id) || ' / ' || count(l.id) as detail
                from courses c join lessons l on l.course_id = c.id
                left join lesson_progress p on p.lesson_id = l.id and p.user_id = ?
                where c.published group by c.id, c.title having count(p.lesson_id) < count(l.id)
                order by count(p.lesson_id) desc, c.title limit 3""").param(me).query(Item.class).list();
        return new Feed(community, projects, learning);
    }
}
