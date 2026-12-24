package com.greenviya.garden;

import com.greenviya.common.ApiException;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Single place for garden-level authorization. Non-members get 404 so ids cannot be probed. */
@Component
public class GardenAccess {
    public enum Role { VIEWER, EDITOR, OWNER }

    private final JdbcClient db;

    public GardenAccess(JdbcClient db) { this.db = db; }

    public Role require(UUID userId, UUID gardenId, Role minimum) {
        Role role = db.sql("select role from garden_members where garden_id = ? and user_id = ?")
                .params(gardenId, userId).query(String.class).optional().map(Role::valueOf)
                .orElseThrow(() -> ApiException.notFound("Garden"));
        if (role.ordinal() < minimum.ordinal()) throw ApiException.forbidden();
        return role;
    }

    public UUID requirePlant(UUID userId, UUID plantId, Role minimum) {
        UUID gardenId = db.sql("select garden_id from plants where id = ?").param(plantId)
                .query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Plant"));
        require(userId, gardenId, minimum);
        return gardenId;
    }
}
