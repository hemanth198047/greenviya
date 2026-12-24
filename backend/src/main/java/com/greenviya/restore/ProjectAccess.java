package com.greenviya.restore;

import com.greenviya.common.ApiException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Project permissions. Owners and admins of the owning organization manage its projects.
 * Private projects look nonexistent to people outside them.
 */
@Component
public class ProjectAccess {
    private final JdbcClient db;

    public ProjectAccess(JdbcClient db) { this.db = db; }

    /** The viewer's project role, or null. Organization admins count as MANAGER. */
    public String role(UUID userId, UUID projectId) {
        return db.sql("""
                select coalesce(
                  (select role from project_members m where m.project_id = p.id and m.user_id = :u),
                  (select 'MANAGER' from org_members o where o.org_id = p.org_id and o.user_id = :u
                     and o.role in ('OWNER','ADMIN')), '') from projects p where p.id = :p""")
                .param("u", userId).param("p", projectId).query(String.class).optional()
                .filter(r -> !r.isEmpty()).orElse(null);
    }

    /** True for project staff and members of the owning organization. */
    public boolean insider(UUID userId, UUID projectId) {
        return role(userId, projectId) != null || db.sql("select exists(select 1 from projects p join org_members o "
                + "on o.org_id = p.org_id where p.id = ? and o.user_id = ?)")
                .params(projectId, userId).query(Boolean.class).single();
    }

    /** Volunteers who have signed up count as participants. */
    public boolean participant(UUID userId, UUID projectId) {
        return insider(userId, projectId) || db.sql("select exists(select 1 from signups s join activities a "
                + "on a.id = s.activity_id where a.project_id = ? and s.user_id = ? and s.status = 'REGISTERED')")
                .params(projectId, userId).query(Boolean.class).single();
    }

    public void requireReadable(UUID userId, UUID projectId) {
        boolean visible = db.sql("select visibility = 'PUBLIC' from projects where id = ?").param(projectId)
                .query(Boolean.class).optional().orElseThrow(() -> ApiException.notFound("Project"));
        if (!visible && !participant(userId, projectId)) throw ApiException.notFound("Project");
    }

    public void requireManager(UUID userId, UUID projectId) {
        requireReadable(userId, projectId);
        String role = role(userId, projectId);
        if (!"LEAD".equals(role) && !"MANAGER".equals(role)) throw ApiException.forbidden();
    }
}
