package com.greenviya.content;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Encyclopedia articles, the plant catalogue, challenges and feature switches. Readers see published articles only. */
@RestController
@RequestMapping("/api/v1")
public class ContentController {
    public record Article(UUID id, String topic, String title, String body, String source, boolean published,
            OffsetDateTime updatedAt) {}
    record ArticleInput(@NotBlank @Size(max = 40) String topic, @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 20000) String body, @Size(max = 500) String source, boolean published) {}
    record SpeciesInput(@NotBlank @Size(max = 100) String commonName, @NotBlank @Size(max = 150) String scientificName,
            @NotBlank @Size(max = 80) String family, @NotNull @Size(max = 200) String regionalNames,
            @NotBlank @Pattern(regexp = "[A-Z_]{2,20}") String category, @NotBlank @Size(max = 200) String nativeRange,
            @NotNull @Pattern(regexp = "LOW|PARTIAL|FULL") String sunlight, @Min(1) @Max(90) int waterIntervalDays,
            @NotNull @Pattern(regexp = "EASY|MODERATE|HARD") String difficulty, boolean edible,
            boolean pollinatorFriendly, Boolean toxicToPets, Boolean toxicToHumans, @Size(max = 500) String toxicityNote,
            @NotNull @Pattern(regexp = "[0-9,]{0,40}") String sowMonths, @NotBlank @Size(max = 1000) String description,
            boolean expertReviewed) {}
    record ChallengeInput(@NotBlank @Size(max = 100) String title, @NotBlank @Size(max = 500) String description,
            @NotNull @Pattern(regexp = "CARE|JOURNAL|OBSERVATION") String metric, @Min(1) @Max(1000) int target,
            @NotNull LocalDate startsOn, @NotNull LocalDate endsOn) {}
    record Flag(boolean enabled) {}

    private static final String SELECT = "select id, topic, title, body, source, published, updated_at from articles ";
    private final JdbcClient db;
    private final Audit audit;

    public ContentController(JdbcClient db, Audit audit) {
        this.db = db;
        this.audit = audit;
    }

    @GetMapping("/articles")
    List<Article> articles() { return db.sql(SELECT + "where published order by topic, title limit 500").query(Article.class).list(); }

    @AdminOnly("CONTENT")
    @GetMapping("/admin/articles")
    List<Article> allArticles() { return db.sql(SELECT + "order by updated_at desc limit 500").query(Article.class).list(); }

    @AdminOnly("CONTENT")
    @PostMapping("/admin/articles")
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ArticleInput in) {
        publishable(in);
        UUID id = db.sql("insert into articles(topic, title, body, source, published) values (?,?,?,?,?) returning id")
                .params(in.topic().trim(), in.title().trim(), in.body(), in.source(), in.published()).query(UUID.class).single();
        audit.log(Current.id(jwt), "ARTICLE_SAVED", id.toString());
    }

    @AdminOnly("CONTENT")
    @PutMapping("/admin/articles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ArticleInput in) {
        publishable(in);
        found(db.sql("update articles set topic=?, title=?, body=?, source=?, published=?, updated_at=now() where id=?")
                .params(in.topic().trim(), in.title().trim(), in.body(), in.source(), in.published(), id).update(), "Article");
        audit.log(Current.id(jwt), "ARTICLE_SAVED", id.toString());
    }

    private static void publishable(ArticleInput in) {
        if (in.published() && (in.source() == null || in.source().isBlank())) {
            throw ApiException.bad("Give a source before publishing");
        }
    }

    @AdminOnly("CONTENT")
    @PostMapping("/admin/species")
    @ResponseStatus(HttpStatus.CREATED)
    void addSpecies(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SpeciesInput in) {
        save(jwt, null, in);
    }

    @AdminOnly("CONTENT")
    @PutMapping("/admin/species/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editSpecies(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody SpeciesInput in) {
        save(jwt, id, in);
    }

    private void save(Jwt jwt, UUID id, SpeciesInput in) {
        String columns = "common_name,scientific_name,family,regional_names,category,native_range,sunlight,water_interval_days,"
                + "difficulty,edible,pollinator_friendly,toxic_to_pets,toxic_to_humans,toxicity_note,sow_months,description,review_status";
        var values = new java.util.ArrayList<Object>(java.util.Arrays.asList(in.commonName().trim(), in.scientificName().trim(),
                in.family().trim(), in.regionalNames().trim(), in.category(), in.nativeRange().trim(), in.sunlight(),
                in.waterIntervalDays(), in.difficulty(), in.edible(), in.pollinatorFriendly(), in.toxicToPets(),
                in.toxicToHumans(), in.toxicityNote(), in.sowMonths(), in.description().trim(),
                in.expertReviewed() ? "EXPERT_REVIEWED" : "UNREVIEWED"));
        String marks = "?" + ",?".repeat(values.size() - 1);
        try {
            if (id == null) {
                db.sql("insert into species(" + columns + ") values (" + marks + ")").params(values).update();
            } else {
                values.add(id);
                found(db.sql("update species set (" + columns + ") = (" + marks + ") where id = ?").params(values).update(), "Species");
            }
        } catch (DuplicateKeyException e) {
            throw ApiException.bad("A species with this name already exists");
        }
        audit.log(Current.id(jwt), "SPECIES_SAVED", in.scientificName());
    }

    @AdminOnly("CONTENT")
    @PostMapping("/admin/challenges")
    @ResponseStatus(HttpStatus.CREATED)
    void challenge(@Valid @RequestBody ChallengeInput in) {
        if (in.endsOn().isBefore(in.startsOn())) throw ApiException.bad("The end date is before the start");
        db.sql("insert into challenges(title, description, metric, target, starts_on, ends_on) values (?,?,?,?,?,?)")
                .params(in.title().trim(), in.description().trim(), in.metric(), in.target(), in.startsOn(), in.endsOn()).update();
    }

    @AdminOnly("CONTENT")
    @GetMapping("/admin/flags")
    List<Map<String, Object>> flags() { return db.sql("select key, enabled from feature_flags order by key").query().listOfRows(); }

    @AdminOnly("CONTENT")
    @PutMapping("/admin/flags/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void flag(@AuthenticationPrincipal Jwt jwt, @PathVariable String key, @RequestBody Flag in) {
        found(db.sql("update feature_flags set enabled = ? where key = ?").params(in.enabled(), key).update(), "Feature");
        audit.log(Current.id(jwt), "FEATURE_" + (in.enabled() ? "ON" : "OFF"), key);
    }

    private static void found(int rows, String what) {
        if (rows == 0) throw ApiException.notFound(what);
    }
}
