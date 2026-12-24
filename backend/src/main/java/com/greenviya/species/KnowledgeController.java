package com.greenviya.species;

import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.common.Experts;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Expert-written knowledge: further plant facts, corrections, and topics beyond plants. */
@RestController
@RequestMapping("/api/v1")
public class KnowledgeController {
    record Facts(@Size(max = 200) String lifespan, @Size(max = 500) String propagation, @Size(max = 200) String flowering,
            @Size(max = 300) String soilPreference, @Size(max = 500) String invasiveNote,
            @Size(max = 4000) String description, boolean reviewed, @NotBlank @Size(max = 500) String summary) {}
    record NewTopic(@NotNull @Pattern(regexp = "BIRD|BUTTERFLY|INSECT|FUNGUS|MAMMAL|REPTILE|AMPHIBIAN|ECOSYSTEM|SOIL|WATER") String kind,
            @NotBlank @Size(max = 150) String title, @NotNull @Pattern(regexp = "CHILD|GENERAL|ADVANCED") String readingLevel,
            @NotBlank @Size(max = 8000) String body, @NotBlank @Size(max = 1000) String references) {}
    public record Detail(String lifespan, String propagation, String flowering, String soilPreference,
            String invasiveNote, String reviewedBy, String expertField) {}
    public record Topic(UUID id, String kind, String title, String readingLevel, String body, String referencesText,
            String author, boolean hasPhoto) {}

    private final JdbcClient db;
    private final Experts experts;
    private final FileStorage storage;
    private final Audit audit;

    public KnowledgeController(JdbcClient db, Experts experts, FileStorage storage, Audit audit) {
        this.db = db;
        this.experts = experts;
        this.storage = storage;
        this.audit = audit;
    }

    @GetMapping("/species/{id}/details")
    Detail details(@PathVariable UUID id) {
        return db.sql("select s.lifespan, s.propagation, s.flowering, s.soil_preference, s.invasive_note, "
                + "u.display_name as reviewed_by, u.expert_field from species s left join users u on u.id = s.reviewed_by "
                + "where s.id = ?").param(id).query(Detail.class).optional()
                .orElseThrow(() -> ApiException.notFound("Species"));
    }

    /** A blank field keeps what is there. Every change is kept with who made it and why. */
    @PutMapping("/species/{id}/details")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void correct(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Facts f) {
        UUID me = Current.id(jwt);
        experts.require(me);
        int n = db.sql("""
                update species set lifespan = coalesce(nullif(?, ''), lifespan),
                  propagation = coalesce(nullif(?, ''), propagation), flowering = coalesce(nullif(?, ''), flowering),
                  soil_preference = coalesce(nullif(?, ''), soil_preference),
                  invasive_note = coalesce(nullif(?, ''), invasive_note), description = coalesce(nullif(?, ''), description),
                  review_status = ?, reviewed_by = ?, reviewed_at = now() where id = ?""")
                .params(f.lifespan(), f.propagation(), f.flowering(), f.soilPreference(), f.invasiveNote(),
                        f.description(), f.reviewed() ? "EXPERT_REVIEWED" : "UNREVIEWED", me, id).update();
        if (n == 0) throw ApiException.notFound("Species");
        db.sql("insert into species_revisions(species_id, expert_id, summary) values (?,?,?)")
                .params(id, me, f.summary()).update();
        audit.log(me, "SPECIES_REVIEW", id.toString());
    }

    @GetMapping("/topics")
    List<Topic> topics(@RequestParam(defaultValue = "") String kind, @RequestParam(defaultValue = "") String level,
            @RequestParam(defaultValue = "") String q) {
        return db.sql("select t.id, t.kind, t.title, t.reading_level, t.body, t.references_text, "
                + "u.display_name as author, t.file_key is not null as has_photo from topics t "
                + "left join users u on u.id = t.author_id where (:k = '' or t.kind = :k) "
                + "and (:l = '' or t.reading_level = :l) and lower(t.title) like :q order by t.title limit 100")
                .param("k", kind).param("l", level).param("q", "%" + q.trim().toLowerCase() + "%")
                .query(Topic.class).list();
    }

    @PostMapping("/topics")
    @ResponseStatus(HttpStatus.CREATED)
    void add(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewTopic t) {
        UUID me = Current.id(jwt);
        experts.require(me);
        db.sql("insert into topics(kind, title, reading_level, body, references_text, author_id) values (?,?,?,?,?,?)")
                .params(t.kind(), t.title(), t.readingLevel(), t.body(), t.references(), me).update();
    }

    @DeleteMapping("/topics/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        experts.require(me);
        if (db.sql("delete from topics where id = ? and author_id = ?").params(id, me).update() == 0) {
            throw ApiException.notFound("Topic");
        }
    }

    @PostMapping("/topics/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void photo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestParam MultipartFile file)
            throws IOException {
        UUID me = Current.id(jwt);
        experts.require(me);
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        if (db.sql("update topics set file_key = ? where id = ? and author_id = ? and file_key is null")
                .params(key, id, me).update() == 0) {
            storage.delete(key);
            throw ApiException.bad("A photo cannot be added to this topic");
        }
    }

    @GetMapping("/topics/{id}/photo")
    ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        String key = db.sql("select file_key from topics where id = ? and file_key is not null").param(id)
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Photo"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(storage.get(key));
    }
}
