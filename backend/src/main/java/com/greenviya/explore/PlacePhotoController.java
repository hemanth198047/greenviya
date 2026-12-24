package com.greenviya.explore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@AdultOnly
@RestController
@RequestMapping("/api/v1/places/{placeId}/photos")
public class PlacePhotoController {
    public record Photo(UUID id, boolean mine) {}

    private final JdbcClient db;
    private final FileStorage storage;

    public PlacePhotoController(JdbcClient db, FileStorage storage) {
        this.db = db;
        this.storage = storage;
    }

    @GetMapping
    List<Photo> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID placeId) {
        return db.sql("select f.id, coalesce(f.user_id = ?, false) as mine from place_photos f "
                + "join places p on p.id = f.place_id where f.place_id = ? and not p.hidden order by f.created_at")
                .params(Current.id(jwt), placeId).query(Photo.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void add(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID placeId, @RequestParam MultipartFile file)
            throws IOException {
        UUID me = Current.id(jwt);
        boolean room = db.sql("select exists(select 1 from places where id = ? and not hidden) "
                + "and (select count(*) from place_photos where place_id = ?) < 20 "
                + "and (select count(*) from place_photos where user_id = ? and created_at > now() - interval '1 day') < 20")
                .params(placeId, placeId, me).query(Boolean.class).single();
        if (!room) throw ApiException.bad("A photo cannot be added here now");
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        db.sql("insert into place_photos(place_id, user_id, file_key) values (?,?,?)").params(placeId, me, key).update();
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> content(@PathVariable UUID placeId, @PathVariable UUID id) {
        String key = db.sql("select f.file_key from place_photos f join places p on p.id = f.place_id "
                + "where f.id = ? and f.place_id = ? and not p.hidden").params(id, placeId)
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Photo"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(storage.get(key));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID placeId, @PathVariable UUID id) {
        if (db.sql("delete from place_photos where id = ? and place_id = ? and user_id = ?")
                .params(id, placeId, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Photo");
        }
    }
}
