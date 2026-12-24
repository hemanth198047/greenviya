package com.greenviya.plant;

import com.greenviya.care.CareService;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Plant records and the digital plant passport. */
@RestController
@RequestMapping("/api/v1")
public class PlantController {
    public record Plant(UUID id, UUID gardenId, String gardenName, UUID speciesId, String commonName,
            String scientificName, String nickname, LocalDate acquiredOn, LocalDate plantedOn, Double purchaseCost,
            String sourceNursery, String locationNote, Double containerLitres, String soilMix, String notes,
            String status, Boolean toxicToPets, Boolean toxicToHumans, String toxicityNote) {}
    public record Event(UUID id, String eventType, OffsetDateTime occurredAt, String note, Double quantity,
            String unit) {}
    public record Measurement(UUID id, LocalDate measuredOn, Double heightCm, Double spreadCm, String note) {}
    public record Passport(Plant plant, List<CareService.Schedule> schedules, List<Event> events,
            List<Measurement> measurements) {}

    record Input(@NotBlank @Size(max = 100) String nickname, UUID speciesId, LocalDate acquiredOn,
            LocalDate plantedOn, @Min(0) Double purchaseCost, @Size(max = 120) String sourceNursery,
            @Size(max = 200) String locationNote, @Positive Double containerLitres, @Size(max = 300) String soilMix,
            @Size(max = 4000) String notes,
            @NotNull @Pattern(regexp = "ACTIVE|HARVESTED|LOST|GIVEN_AWAY") String status) {}
    record NewEvent(
            @NotNull @Pattern(regexp = "WATER|FERTILIZE|REPOT|PRUNE|DISEASE|TREATMENT|FLOWERING|FRUITING|PROPAGATE|INSPECT|MULCH|COMPOST|NOTE") String eventType,
            OffsetDateTime occurredAt, @Size(max = 1000) String note, @Min(0) Double quantity,
            @Size(max = 20) String unit, @Size(max = 64) String clientRef) {}
    record NewMeasurement(@NotNull LocalDate measuredOn, @Min(0) Double heightCm, @Min(0) Double spreadCm,
            @Size(max = 500) String note) {}

    private static final String SELECT = """
            select p.id, p.garden_id, g.name as garden_name, p.species_id, s.common_name, s.scientific_name,
                   p.nickname, p.acquired_on, p.planted_on, p.purchase_cost, p.source_nursery, p.location_note,
                   p.container_litres, p.soil_mix, p.notes, p.status, s.toxic_to_pets, s.toxic_to_humans,
                   s.toxicity_note
            from plants p join gardens g on g.id = p.garden_id left join species s on s.id = p.species_id
            """;

    private final JdbcClient db;
    private final GardenAccess access;
    private final CareService care;

    public PlantController(JdbcClient db, GardenAccess access, CareService care) {
        this.db = db;
        this.access = access;
        this.care = care;
    }

    @GetMapping("/gardens/{gardenId}/plants")
    List<Plant> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        return db.sql(SELECT + " where p.garden_id = ? order by p.created_at").param(gardenId)
                .query(Plant.class).list();
    }

    @PostMapping("/gardens/{gardenId}/plants")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Plant create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody Input in) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        UUID id = db.sql("""
                insert into plants(garden_id, species_id, nickname, acquired_on, planted_on, purchase_cost,
                  source_nursery, location_note, container_litres, soil_mix, notes, status)
                values (?,?,?,?,?,?,?,?,?,?,?,?) returning id""")
                .params(gardenId, in.speciesId(), in.nickname(), in.acquiredOn(), in.plantedOn(), in.purchaseCost(),
                        in.sourceNursery(), in.locationNote(), in.containerLitres(), in.soilMix(), in.notes(),
                        in.status())
                .query(UUID.class).single();
        care.createDefaults(Current.id(jwt), id, in.speciesId());
        return plant(id);
    }

    @GetMapping("/plants/{id}")
    Passport passport(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requirePlant(Current.id(jwt), id, Role.VIEWER);
        List<Event> events = db.sql("select id, event_type, occurred_at, note, quantity, unit from care_events "
                + "where plant_id = ? order by occurred_at desc limit 200").param(id).query(Event.class).list();
        List<Measurement> measurements = db.sql("select id, measured_on, height_cm, spread_cm, note "
                + "from growth_measurements where plant_id = ? order by measured_on").param(id)
                .query(Measurement.class).list();
        return new Passport(plant(id), care.forPlant(id), events, measurements);
    }

    @PutMapping("/plants/{id}")
    Plant update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Input in) {
        access.requirePlant(Current.id(jwt), id, Role.EDITOR);
        db.sql("""
                update plants set species_id=?, nickname=?, acquired_on=?, planted_on=?, purchase_cost=?,
                  source_nursery=?, location_note=?, container_litres=?, soil_mix=?, notes=?, status=?, version=version+1 where id=?""")
                .params(in.speciesId(), in.nickname(), in.acquiredOn(), in.plantedOn(), in.purchaseCost(),
                        in.sourceNursery(), in.locationNote(), in.containerLitres(), in.soilMix(), in.notes(),
                        in.status(), id)
                .update();
        return plant(id);
    }

    @DeleteMapping("/plants/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requirePlant(Current.id(jwt), id, Role.EDITOR);
        db.sql("delete from plants where id = ?").param(id).update();
    }

    @PostMapping("/plants/{id}/events")
    @ResponseStatus(HttpStatus.CREATED)
    void addEvent(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewEvent e) {
        access.requirePlant(Current.id(jwt), id, Role.EDITOR);
        db.sql("insert into care_events(plant_id, user_id, event_type, occurred_at, note, quantity, unit, client_ref) "
                + "values (?,?,?,coalesce(cast(? as timestamptz), now()),?,?,?,?) on conflict (plant_id, client_ref) do nothing")
                .params(id, Current.id(jwt), e.eventType(), e.occurredAt(), e.note(), e.quantity(), e.unit(),
                        e.clientRef())
                .update();
    }

    @PostMapping("/plants/{id}/measurements")
    @ResponseStatus(HttpStatus.CREATED)
    void addMeasurement(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody NewMeasurement m) {
        access.requirePlant(Current.id(jwt), id, Role.EDITOR);
        if (m.heightCm() == null && m.spreadCm() == null) throw ApiException.bad("Enter a height or a spread");
        db.sql("insert into growth_measurements(plant_id, measured_on, height_cm, spread_cm, note) values (?,?,?,?,?)")
                .params(id, m.measuredOn(), m.heightCm(), m.spreadCm(), m.note()).update();
    }

    private Plant plant(UUID id) {
        return db.sql(SELECT + " where p.id = ?").param(id).query(Plant.class).optional()
                .orElseThrow(() -> ApiException.notFound("Plant"));
    }
}
