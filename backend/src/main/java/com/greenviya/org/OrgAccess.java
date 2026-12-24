package com.greenviya.org;

import com.greenviya.common.ApiException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Organizations are private to their members: everyone else gets 404. */
@Component
public class OrgAccess {
    public enum Role { MEMBER, ADMIN, OWNER }

    private final JdbcClient db;

    public OrgAccess(JdbcClient db) { this.db = db; }

    public Role require(UUID userId, UUID orgId, Role minimum) {
        Role role = db.sql("select role from org_members where org_id = ? and user_id = ?").params(orgId, userId)
                .query(String.class).optional().map(Role::valueOf)
                .orElseThrow(() -> ApiException.notFound("Organization"));
        if (role.ordinal() < minimum.ordinal()) throw ApiException.forbidden();
        return role;
    }
}
