package com.greenviya.ai;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Keyword search over Greenviya's own entries, so answers can point at what they used. */
@Component
public class Library {
    public record Source(String ref, String title, String path, boolean expertReviewed) {}
    public record Found(Source source, String text) {}

    private final JdbcClient db;

    private final Embeddings embeddings;
    private final com.greenviya.common.Extensions extensions;

    public Library(JdbcClient db, Embeddings embeddings, com.greenviya.common.Extensions extensions) {
        this.db = db;
        this.embeddings = embeddings;
        this.extensions = extensions;
    }

    public boolean semantic() { return embeddings.configured() && extensions.vector(); }

    private record Entry(String title, String path, String body, boolean reviewed) {}

    /** Embeds every entry again. Run after content changes. A failure leaves the old index in place. */
    @org.springframework.transaction.annotation.Transactional
    public int index() {
        var entries = db.sql("""
                select common_name || ' (' || scientific_name || ')' as title, '/explore/' || id as path,
                  coalesce(description, '') || ' Light: ' || sunlight || '. ' || coalesce(regional_names, '') as body,
                  review_status = 'EXPERT_REVIEWED' as reviewed from species
                union all select title, '/explore', body || ' References: ' || references_text, true from topics
                union all select l.title, '/learn/' || l.course_id, l.body, c.review_status = 'EXPERT_REVIEWED'
                  from lessons l join courses c on c.id = l.course_id where c.published""").query(Entry.class).list();
        db.sql("delete from library_vectors").update();
        for (Entry e : entries) {
            String body = e.body().substring(0, Math.min(2000, e.body().length()));
            db.sql("insert into library_vectors(ref, model, title, path, body, reviewed, embedding) "
                    + "values (?,?,?,?,?,?,?::vector) on conflict do nothing")
                    .params(ref(e.title(), e.path()), embeddings.model(), e.title(), e.path(), body, e.reviewed(),
                            embeddings.embed(e.title() + ". " + body)).update();
        }
        return entries.size();
    }

    private static String ref(String title, String path) { return "S" + Integer.toHexString((title + path).hashCode()); }

    private List<Found> byMeaning(String query) {
        if (!semantic()) return List.of();
        try {
            return db.sql("select title, path, body, reviewed from library_vectors where model = ? "
                    + "order by embedding <=> ?::vector limit 4")
                    .params(embeddings.model(), embeddings.embed(query)).query(Entry.class).list().stream().map(this::found).toList();
        } catch (RuntimeException e) {
            // Keyword search still answers when the embeddings service does not.
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Semantic search failed: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private Found found(Entry r) {
        return new Found(new Source(ref(r.title(), r.path()), r.title(), r.path(), r.reviewed()),
                r.body().substring(0, Math.min(600, r.body().length())));
    }

    public List<Found> search(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        if (q.length() < 3) return List.of();
        String like = "%" + q.substring(0, Math.min(40, q.length())).replace("\\", "").replace("%", "").replace("_", "") + "%";
        List<Entry> rows = db.sql("""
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
                .param("q", like).query(Entry.class).list();
        var out = new java.util.LinkedHashMap<String, Found>();
        byMeaning(q).forEach(f -> out.put(f.source().ref(), f));
        rows.stream().map(this::found).forEach(f -> out.putIfAbsent(f.source().ref(), f));
        return List.copyOf(out.values());
    }
}
