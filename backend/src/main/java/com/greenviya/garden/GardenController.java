package com.greenviya.garden;

import com.greenviya.auth.Tokens;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/gardens")
public class GardenController {
    public record Garden(UUID id, String name, String description, String gardenType, String locationName,
            Double latitude, Double longitude, Double areaSqm, String sunlight, String soilInfo,
            String waterSource, String role, int plantCount, String soilType) {}
    record Input(@NotBlank @Size(max = 100) String name, @Size(max = 2000) String description,
            @NotNull @Pattern(regexp = "INDOOR|BALCONY|TERRACE|KITCHEN|FLOWER|HERBAL|FRUIT|VEGETABLE|VERTICAL|HYDROPONIC|AQUAPONIC|COMMUNITY|SCHOOL|FARM|RESTORATION|ROOFTOP|MICROGREENS|POLLINATOR|NATIVE|BONSAI|TERRARIUM") String gardenType,
            @Size(max = 120) String locationName, @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude, @Min(0) Double areaSqm,
            @NotNull @Pattern(regexp = "LOW|PARTIAL|FULL") String sunlight,
            @Size(max = 500) String soilInfo, @Size(max = 200) String waterSource,
            @Pattern(regexp = "SANDY|LOAMY|CLAY|POTTING_MIX") String soilType) {}
    record Invite(@NotBlank @Email String email, @NotNull @Pattern(regexp = "EDITOR|VIEWER") String role) {}
    record Accept(@NotBlank String code) {}
    public record Member(UUID userId, String displayName, String role) {}

    private static final String SELECT = """
            select g.id, g.name, g.description, g.garden_type, g.location_name, g.latitude, g.longitude, g.area_sqm,
                   g.sunlight, g.soil_info, g.water_source, m.role,
                   (select count(*) from plants p where p.garden_id = g.id and p.status = 'ACTIVE') as plant_count,
                   g.soil_type
            from gardens g join garden_members m on m.garden_id = g.id and m.user_id = ?
            """;

    private final JdbcClient db;
    private final GardenAccess access;
    private final Audit audit;

    public GardenController(JdbcClient db, GardenAccess access, Audit audit) {
        this.db = db;
        this.access = access;
        this.audit = audit;
    }

    @GetMapping
    List<Garden> list(@AuthenticationPrincipal Jwt jwt) {
        return db.sql(SELECT + " order by g.created_at").param(Current.id(jwt)).query(Garden.class).list();
    }

    @GetMapping("/{id}")
    Garden get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return db.sql(SELECT + " where g.id = ?").params(Current.id(jwt), id).query(Garden.class).optional()
                .orElseThrow(() -> ApiException.notFound("Garden"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Garden create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input g) {
        UUID id = db.sql("""
                insert into gardens(name, description, garden_type, location_name, latitude, longitude, area_sqm,
                  sunlight, soil_info, water_source, soil_type) values (?,?,?,?,?,?,?,?,?,?,?) returning id""")
                .params(g.name(), g.description(), g.gardenType(), g.locationName(), g.latitude(), g.longitude(),
                        g.areaSqm(), g.sunlight(), g.soilInfo(), g.waterSource(), g.soilType())
                .query(UUID.class).single();
        db.sql("insert into garden_members(garden_id, user_id, role) values (?,?,'OWNER')")
                .params(id, Current.id(jwt)).update();
        return get(jwt, id);
    }

    @PutMapping("/{id}")
    Garden update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Input g) {
        access.require(Current.id(jwt), id, Role.EDITOR);
        db.sql("""
                update gardens set name=?, description=?, garden_type=?, location_name=?, latitude=?, longitude=?,
                  area_sqm=?, sunlight=?, soil_info=?, water_source=?, soil_type=? where id=?""")
                .params(g.name(), g.description(), g.gardenType(), g.locationName(), g.latitude(), g.longitude(),
                        g.areaSqm(), g.sunlight(), g.soilInfo(), g.waterSource(), g.soilType(), id)
                .update();
        return get(jwt, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.OWNER);
        db.sql("delete from gardens where id = ?").param(id).update();
        audit.log(Current.id(jwt), "GARDEN_DELETE", id.toString());
    }

    @GetMapping("/{id}/members")
    List<Member> members(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.VIEWER);
        return db.sql("select u.id as user_id, u.display_name, m.role from garden_members m "
                + "join users u on u.id = m.user_id where m.garden_id = ? order by u.display_name")
                .param(id).query(Member.class).list();
    }

    /** Returns a one-time code that the owner shares with the invitee. */
    @com.greenviya.common.AdultOnly
    @PostMapping("/{id}/invitations")
    Map<String, String> invite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody Invite in) {
        access.require(Current.id(jwt), id, Role.OWNER);
        String code = Tokens.random();
        db.sql("insert into garden_invitations(garden_id, email, role, code_hash, expires_at) "
                + "values (?, lower(?), ?, ?, now() + interval '7 days')")
                .params(id, in.email().trim(), in.role(), Tokens.sha256(code)).update();
        audit.log(Current.id(jwt), "GARDEN_INVITE", id.toString());
        return Map.of("code", code);
    }

    @com.greenviya.common.AdultOnly
    @PostMapping("/invitations/accept")
    @Transactional
    Map<String, UUID> accept(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Accept in) {
        record Invitation(UUID id, UUID gardenId, String role) {}
        Invitation inv = db.sql("""
                select i.id, i.garden_id, i.role from garden_invitations i join users u on lower(u.email) = i.email
                where i.code_hash = ? and u.id = ? and i.accepted_at is null and i.expires_at > now()
                for update of i""")
                .params(Tokens.sha256(in.code().trim()), Current.id(jwt)).query(Invitation.class).optional()
                .orElseThrow(() -> ApiException.bad("This invitation is invalid, expired or for another email"));
        db.sql("insert into garden_members(garden_id, user_id, role) values (?,?,?) on conflict do nothing")
                .params(inv.gardenId(), Current.id(jwt), inv.role()).update();
        db.sql("update garden_invitations set accepted_at = now() where id = ?").param(inv.id()).update();
        return Map.of("gardenId", inv.gardenId());
    }

    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeMember(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID userId) {
        UUID me = Current.id(jwt);
        access.require(me, id, me.equals(userId) ? Role.VIEWER : Role.OWNER);
        int removed = db.sql("delete from garden_members where garden_id = ? and user_id = ? and role <> 'OWNER'")
                .params(id, userId).update();
        if (removed == 0) throw ApiException.bad("The owner cannot be removed");
    }
}
