package com.greenviya.photo;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.common.UserClock;
import com.greenviya.garden.GardenAccess;
import com.greenviya.garden.GardenAccess.Role;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class PhotoController {
    public record Photo(UUID id, String caption, LocalDate takenOn) {}

    private final JdbcClient db;
    private final GardenAccess access;
    private final FileStorage storage;
    private final UserClock clock;

    public PhotoController(JdbcClient db, GardenAccess access, FileStorage storage, UserClock clock) {
        this.db = db;
        this.access = access;
        this.storage = storage;
        this.clock = clock;
    }

    @GetMapping("/plants/{plantId}/photos")
    List<Photo> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId) {
        access.requirePlant(Current.id(jwt), plantId, Role.VIEWER);
        return db.sql("select id, caption, taken_on from photos where plant_id = ? order by taken_on, created_at")
                .param(plantId).query(Photo.class).list();
    }

    @PostMapping("/plants/{plantId}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    void upload(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID plantId, @RequestParam MultipartFile file,
            @RequestParam(required = false) String caption,
            @RequestParam(required = false) String clientRef) throws IOException {
        UUID me = Current.id(jwt);
        access.requirePlant(me, plantId, Role.EDITOR);
        if (caption != null && caption.length() > 200) throw ApiException.bad("Caption is too long");
        if (clientRef != null && (clientRef.length() > 64 || db.sql("select exists(select 1 from photos where plant_id = ? and client_ref = ?)")
                .params(plantId, clientRef).query(Boolean.class).single())) return;
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        db.sql("insert into photos(plant_id, user_id, file_key, caption, taken_on, client_ref) values (?,?,?,?,?,?)")
                .params(plantId, me, key, caption, clock.today(me), clientRef).update();
    }

    @GetMapping("/photos/{id}/content")
    ResponseEntity<byte[]> content(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        record Row(UUID plantId, String fileKey) {}
        Row row = db.sql("select plant_id, file_key from photos where id = ?").param(id).query(Row.class)
                .optional().orElseThrow(() -> ApiException.notFound("Photo"));
        access.requirePlant(Current.id(jwt), row.plantId(), Role.VIEWER);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .body(storage.get(row.fileKey()));
    }

    @DeleteMapping("/photos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID plantId = db.sql("select plant_id from photos where id = ?").param(id).query(UUID.class)
                .optional().orElseThrow(() -> ApiException.notFound("Photo"));
        access.requirePlant(Current.id(jwt), plantId, Role.EDITOR);
        db.sql("delete from photos where id = ?").param(id).update();
    }

    @Scheduled(fixedDelay = 60_000)
    void purgeDeletedFiles() {
        for (String key : db.sql("select file_key from file_deletions limit 100").query(String.class).list()) {
            storage.delete(key);
            db.sql("delete from file_deletions where file_key = ?").param(key).update();
        }
    }
}
