package com.greenviya.community;

import com.greenviya.common.ApiException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Authorization for groups. Private groups look nonexistent to non-members. */
@Component
public class GroupAccess {
    public enum Role { MEMBER, MODERATOR, OWNER }

    private final JdbcClient db;

    public GroupAccess(JdbcClient db) { this.db = db; }

    public Role role(UUID userId, UUID groupId) {
        return db.sql("select role from group_members where group_id = ? and user_id = ?").params(groupId, userId)
                .query(String.class).optional().map(Role::valueOf).orElse(null);
    }

    public Role require(UUID userId, UUID groupId, Role minimum) {
        Role role = role(userId, groupId);
        if (role == null) {
            requireReadable(userId, groupId);
            throw ApiException.forbidden();
        }
        if (role.ordinal() < minimum.ordinal()) throw ApiException.forbidden();
        return role;
    }

    /** Public groups are readable by any signed-in person who is not banned from them. */
    public void requireReadable(UUID userId, UUID groupId) {
        boolean ok = db.sql("""
                select exists(select 1 from groups g where g.id = :g
                  and not exists(select 1 from group_bans b where b.group_id = g.id and b.user_id = :u)
                  and (g.visibility = 'PUBLIC'
                       or exists(select 1 from group_members m where m.group_id = g.id and m.user_id = :u)))""")
                .param("g", groupId).param("u", userId).query(Boolean.class).single();
        if (!ok) throw ApiException.notFound("Group");
    }
}
