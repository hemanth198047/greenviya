package com.greenviya.profile;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Climate, plants already owned and photos of the space, asked at onboarding. All optional. */
@RestController
@RequestMapping("/api/v1/me/space")
public class SpaceController {
    public record Space(String climate, String existingPlants, List<UUID> photos) {}
    record Update(@Pattern(regexp = "TROPICAL|DRY|TEMPERATE|CONTINENTAL|HIGHLAND") String climate,
            @Size(max = 1000) String existingPlants) {}

    private final JdbcClient db;
    private final FileStorage storage;

    public SpaceController(JdbcClient db, FileStorage storage) {
        this.db = db;
        this.storage = storage;
    }

    @GetMapping
    Space get(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        List<UUID> photos = db.sql("select id from space_photos where user_id = ? order by created_at").param(me)
                .query(UUID.class).list();
        record Row(String climate, String existingPlants) {}
        Row r = db.sql("select climate, existing_plants from profiles where user_id = ?").param(me).query(Row.class).single();
        return new Space(r.climate(), r.existingPlants(), photos);
    }

    @PutMapping
    Space put(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Update in) {
        db.sql("update profiles set climate = ?, existing_plants = ? where user_id = ?")
                .params(in.climate(), in.existingPlants(), Current.id(jwt)).update();
        return get(jwt);
    }

    @PostMapping(path = "/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    void add(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) throws IOException {
        if (get(jwt).photos().size() >= 5) throw ApiException.bad("Up to five photos");
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        db.sql("insert into space_photos(user_id, file_key) values (?,?)").params(Current.id(jwt), key).update();
    }

    @GetMapping("/photos/{id}")
    ResponseEntity<byte[]> photo(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        String key = db.sql("select file_key from space_photos where id = ? and user_id = ?").params(id, Current.id(jwt))
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Photo"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(storage.get(key));
    }

    @DeleteMapping("/photos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("delete from space_photos where id = ? and user_id = ?").params(id, Current.id(jwt)).update();
    }
}
