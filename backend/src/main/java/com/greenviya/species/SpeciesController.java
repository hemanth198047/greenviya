package com.greenviya.species;

import com.greenviya.common.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/species")
public class SpeciesController {
    public record Species(UUID id, String commonName, String scientificName, String family, String regionalNames,
            String category, String nativeRange, String sunlight, int waterIntervalDays,
            Integer fertilizeIntervalDays, Integer pruneIntervalDays, String difficulty, Double minTempC,
            Double maxTempC, Double minPotLitres, boolean edible, boolean pollinatorFriendly, Boolean toxicToPets,
            Boolean toxicToHumans, String toxicityNote, String sowMonths, String description, String reviewStatus, boolean fragrant, boolean privacyScreen) {}

    private final JdbcClient db;

    public SpeciesController(JdbcClient db) { this.db = db; }

    @GetMapping
    List<Species> search(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String category) {
        String like = "%" + q.trim().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return db.sql("""
                select * from species
                where (lower(common_name) like ? or lower(scientific_name) like ? or lower(regional_names) like ?)
                  and (? = '' or category = ?)
                order by common_name limit 100""")
                .params(like, like, like, category, category).query(Species.class).list();
    }

    @GetMapping("/{id}")
    Species get(@PathVariable UUID id) {
        return db.sql("select * from species where id = ?").param(id).query(Species.class).optional()
                .orElseThrow(() -> ApiException.notFound("Species"));
    }
}
