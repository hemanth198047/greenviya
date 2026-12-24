package com.greenviya.growing;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Harvests, expenses, soil test records and composting. */
@RestController
@RequestMapping("/api/v1")
public class GrowingController {
    record NewHarvest(@NotNull LocalDate harvestedOn, @NotNull @Positive Double weightGrams, @Min(0) Double estimatedValue) {}
    record NewExpense(@NotNull LocalDate spentOn, @NotNull @Pattern(regexp = "PLANTS|SEEDS|SOIL|POTS|TOOLS|WATER|OTHER") String category,
            @NotNull @Positive Double amount, @Size(max = 200) String note) {}
    record NewSoilTest(@NotNull LocalDate testedOn, @Min(0) @DecimalMax("14") Double ph, @Min(0) Double nitrogen,
            @Min(0) Double phosphorus, @Min(0) Double potassium, @Size(max = 500) String note) {}
    record NewBatch(@NotNull @Pattern(regexp = "COMPOST|VERMICOMPOST|LEAF|KITCHEN") String method,
            @NotNull LocalDate startedOn, @NotNull @Positive Double inputKg) {}
    record Finish(@NotNull @Min(0) Double outputKg, @NotNull LocalDate completedOn) {}
    public record Harvest(UUID id, String plantName, LocalDate harvestedOn, double weightGrams, Double estimatedValue,
            String currency) {}
    public record Expense(UUID id, LocalDate spentOn, String category, double amount, String currency, String note) {}
    public record SoilTest(UUID id, LocalDate testedOn, Double ph, Double nitrogen, Double phosphorus,
            Double potassium, String note, String advice) {}
    private record SoilRow(UUID id, LocalDate testedOn, Double ph, Double nitrogen, Double phosphorus,
            Double potassium, String note) {}
    public record Batch(UUID id, String method, LocalDate startedOn, double inputKg, Double outputKg,
            LocalDate completedOn) {}
    public record Growing(List<Harvest> harvests, List<Expense> expenses, List<SoilTest> soilTests, List<Batch> compost) {}

    private final JdbcClient db;
    private final GardenAccess access;

    public GrowingController(JdbcClient db, GardenAccess access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping("/gardens/{gardenId}/growing")
    Growing all(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId) {
        access.require(Current.id(jwt), gardenId, Role.VIEWER);
        var harvests = db.sql("select h.id, p.nickname as plant_name, h.harvested_on, h.weight_grams, h.estimated_value, "
                + "h.currency from harvests h join plants p on p.id = h.plant_id where p.garden_id = ? "
                + "order by h.harvested_on desc").param(gardenId).query(Harvest.class).list();
        var expenses = db.sql("select id, spent_on, category, amount, currency, note from expenses where garden_id = ? "
                + "order by spent_on desc").param(gardenId).query(Expense.class).list();
        var soil = db.sql("select id, tested_on, ph, nitrogen, phosphorus, potassium, note from soil_tests "
                + "where garden_id = ? order by tested_on desc").param(gardenId).query(SoilRow.class).list().stream()
                .map(r -> new SoilTest(r.id(), r.testedOn(), r.ph(), r.nitrogen(), r.phosphorus(), r.potassium(),
                        r.note(), advice(r.ph()))).toList();
        var compost = db.sql("select id, method, started_on, input_kg, output_kg, completed_on from compost_batches "
                + "where garden_id = ? order by started_on desc").param(gardenId).query(Batch.class).list();
        return new Growing(harvests, expenses, soil, compost);
    }

    @PostMapping("/plants/{plantId}/harvests")
    @ResponseStatus(HttpStatus.CREATED)
    void harvest(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId, @Valid @RequestBody NewHarvest h) {
        UUID me = Current.id(jwt);
        access.requirePlant(me, plantId, Role.EDITOR);
        db.sql("insert into harvests(plant_id, harvested_on, weight_grams, estimated_value, currency) "
                + "select ?,?,?,?, currency from profiles where user_id = ?")
                .params(plantId, h.harvestedOn(), h.weightGrams(), h.estimatedValue(), me).update();
    }

    @PostMapping("/gardens/{gardenId}/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    void expense(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewExpense e) {
        UUID me = Current.id(jwt);
        access.require(me, gardenId, Role.EDITOR);
        db.sql("insert into expenses(garden_id, spent_on, category, amount, note, currency) "
                + "select ?,?,?,?,?, currency from profiles where user_id = ?")
                .params(gardenId, e.spentOn(), e.category(), e.amount(), e.note(), me).update();
    }

    @PostMapping("/gardens/{gardenId}/soil-tests")
    @ResponseStatus(HttpStatus.CREATED)
    void soil(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewSoilTest s) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into soil_tests(garden_id, tested_on, ph, nitrogen, phosphorus, potassium, note) values (?,?,?,?,?,?,?)")
                .params(gardenId, s.testedOn(), s.ph(), s.nitrogen(), s.phosphorus(), s.potassium(), s.note()).update();
    }

    @PostMapping("/gardens/{gardenId}/compost")
    @ResponseStatus(HttpStatus.CREATED)
    void compost(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @Valid @RequestBody NewBatch b) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        db.sql("insert into compost_batches(garden_id, method, started_on, input_kg) values (?,?,?,?)")
                .params(gardenId, b.method(), b.startedOn(), b.inputKg()).update();
    }

    @PostMapping("/gardens/{gardenId}/compost/{batchId}/finish")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void finish(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID gardenId, @PathVariable UUID batchId,
            @Valid @RequestBody Finish f) {
        access.require(Current.id(jwt), gardenId, Role.EDITOR);
        int n = db.sql("update compost_batches set output_kg = ?, completed_on = ? where id = ? and garden_id = ?")
                .params(f.outputKg(), f.completedOn(), batchId, gardenId).update();
        if (n == 0) throw ApiException.notFound("Batch");
    }

    private static String advice(Double ph) {
        if (ph == null) return "Record pH to get guidance.";
        if (ph < 5.5) return "Strongly acidic for most garden plants. Confirm with a lab test before adding agricultural lime.";
        if (ph > 7.8) return "Alkaline; iron may be hard for plants to take up. Add organic matter and retest.";
        return "Within the range most garden plants tolerate.";
    }
}
