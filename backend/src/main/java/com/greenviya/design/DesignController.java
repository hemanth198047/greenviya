package com.greenviya.design;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Garden designer: a to-scale plan of one space, with plain compatibility warnings. */
@RestController
@RequestMapping("/api/v1/gardens/{gardenId}/designs")
public class DesignController {
    public record Item(@NotBlank @Size(max = 80) String label, UUID speciesId, @NotNull Double x, @NotNull Double y,
            @jakarta.validation.constraints.Pattern(regexp = "PLANT|PATH|LAWN|SEATING|WATER|IRRIGATION") String kind) {}
    static final java.util.Set<String> KINDS = java.util.Set.of("PLANT", "PATH", "LAWN", "SEATING", "WATER", "IRRIGATION");
    record Input(@NotBlank @Size(max = 100) String name, @DecimalMin("0.5") @DecimalMax("200") double widthM,
            @DecimalMin("0.5") @DecimalMax("200") double depthM, @NotNull @Size(max = 300) List<@Valid Item> items) {}
    record Row(UUID id, String name, double widthM, double depthM, String items, UUID backgroundPhotoId) {}
    public record Design(UUID id, String name, double widthM, double depthM, List<Item> items, List<String> warnings,
            UUID backgroundPhotoId) {}
    private record Species(String commonName, String sunlight, Boolean toxicToPets, Boolean toxicToHumans) {}
    private record Context(String sunlight, boolean hasPets, boolean hasChildren) {}

    private final JdbcClient db;
    private final GardenAccess access;
    private final ObjectMapper json;

    public DesignController(JdbcClient db, GardenAccess access, ObjectMapper json) {
        this.db = db;
        this.access = access;
        this.json = json;
    }

    @GetMapping
    List<Design> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        UUID me = Current.id(jwt);
        access.require(me, gardenId, Role.VIEWER);
        Context context = db.sql("select g.sunlight, p.has_pets, p.has_children from gardens g, profiles p "
                + "where g.id = ? and p.user_id = ?").params(gardenId, me).query(Context.class).single();
        return db.sql("select id, name, width_m, depth_m, items, background_photo_id from garden_designs where garden_id = ? order by updated_at desc")
                .param(gardenId).query(Row.class).list().stream().map(r -> {
                    List<Item> items = json.readValue(r.items(), new TypeReference<List<Item>>() {});
                    return new Design(r.id(), r.name(), r.widthM(), r.depthM(), items, warnings(items, context), r.backgroundPhotoId());
                }).toList();
    }

    private List<String> warnings(List<Item> items, Context c) {
        var out = new LinkedHashSet<String>();
        for (Item item : items) {
            if (item.speciesId() == null) continue;
            db.sql("select common_name, sunlight, toxic_to_pets, toxic_to_humans from species where id = ?")
                    .param(item.speciesId()).query(Species.class).optional().ifPresent(s -> {
                        if ("FULL".equals(s.sunlight()) && "LOW".equals(c.sunlight())) out.add(s.commonName() + " needs more sun than this garden gets.");
                        if (c.hasPets() && Boolean.TRUE.equals(s.toxicToPets())) out.add(s.commonName() + " is toxic to pets.");
                        if (c.hasChildren() && Boolean.TRUE.equals(s.toxicToHumans())) out.add(s.commonName() + " is toxic if eaten; keep it out of children's reach.");
                        if (c.hasPets() && s.toxicToPets() == null) out.add(s.commonName() + ": pet toxicity has not been assessed.");
                    });
        }
        var placed = items.stream().map(Item::speciesId).filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        db.sql("select c.plant_a, c.plant_b, a.common_name as a_name, b.common_name as b_name, c.reason from companion_pairs c "
                + "join species a on a.id = c.plant_a join species b on b.id = c.plant_b where c.relation = 'AVOID'")
                .query((rs, n) -> {
                    if (placed.contains(rs.getObject("plant_a", UUID.class)) && placed.contains(rs.getObject("plant_b", UUID.class))) {
                        out.add(rs.getString("a_name") + " and " + rs.getString("b_name") + " are better apart: " + rs.getString("reason"));
                    }
                    return n;
                }).list();
        return List.copyOf(out);
    }

    private String validated(Input in) {
        for (Item i : in.items()) {
            if (i.x() < 0 || i.y() < 0 || i.x() > in.widthM() || i.y() > in.depthM()) {
                throw ApiException.bad("Everything must sit inside the plan");
            }
        }
        return json.writeValueAsString(in.items());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody Input in) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        return Map.of("id", db.sql("insert into garden_designs(garden_id, name, width_m, depth_m, items) values (?,?,?,?,?) returning id")
                .params(gardenId, in.name().trim(), in.widthM(), in.depthM(), validated(in)).query(UUID.class).single());
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id,
            @Valid @RequestBody Input in) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        if (db.sql("update garden_designs set name=?, width_m=?, depth_m=?, items=?, updated_at=now() where id=? and garden_id=?")
                .params(in.name().trim(), in.widthM(), in.depthM(), validated(in), id, gardenId).update() == 0) {
            throw ApiException.notFound("Design");
        }
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("delete from garden_designs where id = ? and garden_id = ?").params(id, gardenId).update();
    }
}
