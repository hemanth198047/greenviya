package com.greenviya.growing;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Microgreens, seed saving, crop rotation, a family growing plan and savings. */
@RestController
@RequestMapping("/api/v1")
public class FoodController {
    record NewMicro(@NotBlank @Size(max = 60) String crop, @NotNull LocalDate sownOn) {}
    record Cut(@NotNull LocalDate harvestedOn, @NotNull @Min(0) Double yieldGrams) {}
    record NewSeed(@NotBlank @Size(max = 60) String crop, @NotNull LocalDate savedOn, @Size(max = 200) String quantityNote,
            @Min(0) @Max(100) Integer germinationPercent) {}
    record NewBed(@NotBlank @Size(max = 60) String bed, @NotBlank @Size(max = 60) String cropFamily,
            @NotBlank @Size(max = 60) String crop, @NotNull LocalDate plantedOn) {}
    public record Micro(UUID id, String crop, LocalDate sownOn, LocalDate harvestedOn, Double yieldGrams) {}
    public record Seed(UUID id, String crop, LocalDate savedOn, String quantityNote, Integer germinationPercent) {}
    public record Bed(UUID id, String bed, String cropFamily, String crop, LocalDate plantedOn) {}
    public record BedResult(String warning) {}
    public record Savings(String currency, double harvestValue, double spent, double net) {}
    public record Food(List<Micro> microgreens, List<Seed> seeds, List<Bed> beds, List<Savings> savings) {}
    public record PlanLine(String crop, int plants, String note) {}
    public record Plan(String basis, List<PlanLine> lines) {}

    private final JdbcClient db;
    private final GardenAccess access;

    public FoodController(JdbcClient db, GardenAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping("/gardens/{gardenId}/food")
    Food all(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        var micro = db.sql("select id, crop, sown_on, harvested_on, yield_grams from microgreen_batches "
                + "where garden_id = ? order by sown_on desc").param(gardenId).query(Micro.class).list();
        var seeds = db.sql("select id, crop, saved_on, quantity_note, germination_percent from seed_lots "
                + "where garden_id = ? order by saved_on desc").param(gardenId).query(Seed.class).list();
        var beds = db.sql("select id, bed, crop_family, crop, planted_on from bed_plantings where garden_id = ? "
                + "order by bed, planted_on desc").param(gardenId).query(Bed.class).list();
        var savings = db.sql("""
                select currency, sum(value) as harvest_value, sum(cost) as spent, sum(value) - sum(cost) as net from (
                  select h.currency, coalesce(h.estimated_value, 0) as value, 0 as cost
                    from harvests h join plants p on p.id = h.plant_id where p.garden_id = ?
                  union all select currency, 0, amount from expenses where garden_id = ?) t
                group by currency order by currency""").params(gardenId, gardenId).query(Savings.class).list();
        return new Food(micro, seeds, beds, savings);
    }

    @PostMapping("/gardens/{gardenId}/microgreens")
    @ResponseStatus(HttpStatus.CREATED)
    void sow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewMicro m) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into microgreen_batches(garden_id, crop, sown_on) values (?,?,?)")
                .params(gardenId, m.crop(), m.sownOn()).update();
    }

    @PostMapping("/gardens/{gardenId}/microgreens/{id}/harvest")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cut(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID id,
            @Valid @RequestBody Cut c) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        int n = db.sql("update microgreen_batches set harvested_on = ?, yield_grams = ? "
                + "where id = ? and garden_id = ? and sown_on <= ?")
                .params(c.harvestedOn(), c.yieldGrams(), id, gardenId, c.harvestedOn()).update();
        if (n == 0) throw ApiException.bad("Check the batch and that the harvest is after sowing");
    }

    @PostMapping("/gardens/{gardenId}/seeds")
    @ResponseStatus(HttpStatus.CREATED)
    void seed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewSeed s) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into seed_lots(garden_id, crop, saved_on, quantity_note, germination_percent) values (?,?,?,?,?)")
                .params(gardenId, s.crop(), s.savedOn(), s.quantityNote(), s.germinationPercent()).update();
    }

    /** Warns when the same plant family was grown in the same bed within a year before. */
    @PostMapping("/gardens/{gardenId}/beds")
    @ResponseStatus(HttpStatus.CREATED)
    BedResult bed(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewBed b) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        boolean repeat = db.sql("select exists(select 1 from bed_plantings where garden_id = ? and lower(bed) = lower(?) "
                + "and lower(crop_family) = lower(?) and planted_on between ? and ?)")
                .params(gardenId, b.bed(), b.cropFamily(), b.plantedOn().minusYears(1), b.plantedOn())
                .query(Boolean.class).single();
        db.sql("insert into bed_plantings(garden_id, bed, crop_family, crop, planted_on) values (?,?,?,?,?)")
                .params(gardenId, b.bed(), b.cropFamily(), b.crop(), b.plantedOn()).update();
        return new BedResult(repeat ? "The same plant family grew in this bed within the last year. Pests and "
                + "diseases can build up; consider another family next time." : null);
    }

    /** Rough starting quantities. They are not expert reviewed, and yields vary widely. */
    @GetMapping("/food-plan")
    Plan plan(@RequestParam int people) {
        if (people < 1 || people > 20) throw ApiException.bad("Choose between 1 and 20 people");
        return new Plan("A rough starting point, not expert reviewed. Yields vary with season, variety and space.",
                List.of(new PlanLine("Tomato", 3 * people, "Full sun, support the stems"),
                        new PlanLine("Chilli", people, "Full sun"),
                        new PlanLine("Spinach or amaranth", 10 * people, "Sow a few every two weeks"),
                        new PlanLine("Coriander", 8 * people, "Sow a few every two weeks"),
                        new PlanLine("Beans", 6 * people, "Climbing types save floor space"),
                        new PlanLine("Mint", Math.max(1, people / 2), "Keep in its own pot")));
    }
}
