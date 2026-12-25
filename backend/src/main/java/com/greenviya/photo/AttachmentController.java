package com.greenviya.photo;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.Admins;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.community.GroupAccess;
import com.greenviya.restore.ProjectAccess;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** One picture each for a group, listing, business, tree or support request. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/attachments")
public class AttachmentController {
    enum Kind {
        GROUP("group_id"), LISTING("listing_id"), BUSINESS("business_id"), TREE("tree_id"), TICKET("ticket_id");
        final String column;
        Kind(String column) { this.column = column; }
    }

    private final JdbcClient db;
    private final FileStorage storage;
    private final GroupAccess groups;
    private final ProjectAccess projects;
    private final Admins admins;

    public AttachmentController(JdbcClient db, FileStorage storage, GroupAccess groups, ProjectAccess projects,
            Admins admins) {
        this.db = db;
        this.storage = storage;
        this.groups = groups;
        this.projects = projects;
        this.admins = admins;
    }

    @PostMapping("/{kind}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void put(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind, @PathVariable UUID id,
            @RequestParam MultipartFile file) throws IOException {
        Kind k = kind(kind);
        check(Current.id(jwt), k, id, true);
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        // Replacing deletes the old row so that its file is queued for removal.
        db.sql("delete from attachments where " + k.column + " = ?").param(id).update();
        db.sql("insert into attachments(" + k.column + ", file_key) values (?,?)").params(id, key).update();
    }

    @GetMapping("/{kind}/{id}")
    ResponseEntity<byte[]> get(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind, @PathVariable UUID id) {
        Kind k = kind(kind);
        check(Current.id(jwt), k, id, false);
        String key = db.sql("select file_key from attachments where " + k.column + " = ?").param(id)
                .query(String.class).optional().orElseThrow(() -> ApiException.notFound("Photo"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(storage.get(key));
    }

    @DeleteMapping("/{kind}/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable String kind, @PathVariable UUID id) {
        Kind k = kind(kind);
        check(Current.id(jwt), k, id, true);
        db.sql("delete from attachments where " + k.column + " = ?").param(id).update();
    }

    private static Kind kind(String value) {
        for (Kind k : Kind.values()) if (k.name().equalsIgnoreCase(value)) return k;
        throw ApiException.notFound("Photo");
    }

    private boolean exists(String sql, Object... params) {
        return db.sql("select exists(" + sql + ")").params(params).query(Boolean.class).single();
    }

    private void check(UUID me, Kind kind, UUID id, boolean write) {
        switch (kind) {
            case GROUP -> {
                if (write) groups.require(me, id, GroupAccess.Role.MODERATOR);
                else groups.requireReadable(me, id);
            }
            case BUSINESS -> market("select 1 from businesses b where b.id = ?", me, id, write);
            case LISTING -> market("select 1 from listings l join businesses b on b.id = l.business_id where l.id = ?",
                    me, id, write);
            case TREE -> {
                UUID project = db.sql("select project_id from trees where id = ?").param(id).query(UUID.class)
                        .optional().orElseThrow(() -> ApiException.notFound("Tree"));
                projects.requireReadable(me, project);
                if (write && !projects.participant(me, project)) throw ApiException.forbidden();
            }
            case TICKET -> {
                boolean own = exists("select 1 from support_tickets where id = ? and user_id = ?", id, me);
                if (!own && (write || !admins.is(me) || !exists("select 1 from support_tickets where id = ?", id))) {
                    throw ApiException.notFound("Request");
                }
            }
        }
    }

    /** Owners change pictures; everyone else sees them only for approved, visible sellers. */
    private void market(String base, UUID me, UUID id, boolean write) {
        if (exists(base + " and b.owner_id = ?", id, me)) return;
        String visible = base.contains("listings l") ? " and b.status = 'APPROVED' and l.active and not l.hidden"
                : " and b.status = 'APPROVED'";
        if (write || !exists(base + visible, id)) throw ApiException.notFound("Item");
    }
}
