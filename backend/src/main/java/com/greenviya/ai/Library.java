package com.greenviya.ai;

import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Keyword search over Greenviya's own entries, so answers can point at what they used. */
@Component
public class Library {
    public record Source(String ref, String title, String path, boolean expertReviewed) {}
    public record Found(Source source, String text) {}

    private final JdbcClient db;

    public Library(JdbcClient db) { this.db = db; }

    public List<Found> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        if (q.length() < 3) return List.of();
        String like = "%" + q.substring(0, Math.min(40, q.length())).replace("\\", "").replace("%", "").replace("_", "") + "%";
        record Row(String title, String path, String body, boolean reviewed) {}
        List<Row> rows = db.sql("""
                (select common_name || ' (' || scientific_name || ')' as title, '/explore/' || id as path,
                   description || ' Light: ' || sunlight || '. Water about every ' || water_interval_days || ' days.' as body,
                   review_status = 'EXPERT_REVIEWED' as reviewed from species
                   where lower(common_name) like :q or lower(scientific_name) like :q or lower(regional_names) like :q limit 3)
                union all
                (select title, '/explore', body || ' References: ' || references_text, true from topics
                   where lower(title) like :q or lower(body) like :q limit 2)
                union all
                (select l.title, '/learn/' || l.course_id, l.body, c.review_status = 'EXPERT_REVIEWED'
                   from lessons l join courses c on c.id = l.course_id
                   where lower(l.title) like :q or lower(l.body) like :q limit 2)""")
                .param("q", like).query(Row.class).list();
        List<Found> out = new ArrayList<>();
        for (Row r : rows) {
            String ref = "S" + Integer.toHexString((r.title() + r.path()).hashCode());
            out.add(new Found(new Source(ref, r.title(), r.path(), r.reviewed()),
                    r.body().substring(0, Math.min(600, r.body().length()))));
        }
        return out;
    }
}
