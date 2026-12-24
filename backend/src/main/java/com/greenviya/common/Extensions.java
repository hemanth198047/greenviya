package com.greenviya.common;

import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * PostGIS and pgvector are used when the database offers them and the application may enable them.
 * Without them everything still works: distances are computed in SQL and search is by keyword.
 */
@Component
public class Extensions {
    private final JdbcTemplate db;
    private volatile boolean postgis;
    private volatile boolean vector;

    public Extensions(JdbcTemplate db) { this.db = db; }

    public boolean postgis() { return postgis; }
    public boolean vector() { return vector; }

    @EventListener(ApplicationReadyEvent.class)
    void enable() {
        postgis = attempt("create extension if not exists postgis",
                "create index if not exists businesses_geo on businesses using gist "
                        + "((st_setsrid(st_makepoint(longitude, latitude), 4326)::geography))");
        vector = attempt("create extension if not exists vector",
                "create table if not exists library_vectors (ref text not null, model text not null, title text not null, "
                        + "path text not null, body text not null, reviewed boolean not null, embedding vector not null, "
                        + "primary key (ref, model))");
    }

    private boolean attempt(String... statements) {
        try {
            for (String sql : statements) db.execute(sql);
            return true;
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).info("Optional database extension not available: {}", statements[0]);
            return false;
        }
    }
}
