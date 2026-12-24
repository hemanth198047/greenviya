package com.greenviya.community;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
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

/** Direct messages between people who share a group, post and proposal photos, and seed exchanges. */
@AdultOnly
@RestController
@RequestMapping("/api/v1")
public class MessageController {
    record Send(@NotBlank @Size(max = 2000) String body) {}
    record Answer(@Pattern(regexp = "ACCEPTED|DECLINED|COMPLETED") String status) {}
    public record Contact(UUID userId, String displayName, String expertField, long unread) {}
    public record Message(UUID id, boolean mine, String body, OffsetDateTime createdAt) {}
    public record Exchange(UUID id, UUID requesterId, String requester, String message, String status, boolean mine,
            boolean ownPost) {}

    /** Shares a group and neither has blocked the other. */
    private static final String REACHABLE = "exists(select 1 from group_members a join group_members b "
            + "on a.group_id = b.group_id where a.user_id = :me and b.user_id = u.id) and u.id <> :me "
            + "and not exists(select 1 from blocks x where (x.blocker_id = :me and x.blocked_id = u.id) "
            + "or (x.blocker_id = u.id and x.blocked_id = :me))";

    private final JdbcClient db;
    private final Safety safety;
    private final GroupAccess access;
    private final FileStorage storage;

    public MessageController(JdbcClient db, Safety safety, GroupAccess access, FileStorage storage) {
        this.db = db;
        this.safety = safety;
        this.access = access;
        this.storage = storage;
    }

    @GetMapping("/messages")
    List<Contact> contacts(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select u.id as user_id, u.display_name, u.expert_field, (select count(*) from direct_messages m "
                + "where m.sender_id = u.id and m.recipient_id = :me and m.read_at is null) as unread from users u where "
                + REACHABLE + " order by unread desc, u.display_name limit 200")
                .param("me", Current.id(jwt)).query(Contact.class).list();
    }

    private void reachable(UUID me, UUID other) {
        if (!db.sql("select exists(select 1 from users u where u.id = :o and " + REACHABLE + ")").param("me", me)
                .param("o", other).query(Boolean.class).single()) {
            throw ApiException.notFound("Person");
        }
    }

    @GetMapping("/messages/{other}")
    @Transactional
    List<Message> thread(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID other) {
        UUID me = Current.id(jwt);
        reachable(me, other);
        db.sql("update direct_messages set read_at = now() where sender_id = ? and recipient_id = ? and read_at is null")
                .params(other, me).update();
        return db.sql("select * from (select id, sender_id = :me as mine, body, created_at from direct_messages "
                + "where (sender_id = :me and recipient_id = :o) or (sender_id = :o and recipient_id = :me) "
                + "order by created_at desc limit 100) t order by created_at")
                .param("me", me).param("o", other).query(Message.class).list();
    }

    @PostMapping("/messages/{other}")
    @ResponseStatus(HttpStatus.CREATED)
    void send(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID other, @Valid @RequestBody Send in) {
        UUID me = Current.id(jwt);
        reachable(me, other);
        safety.check(me, "direct_messages", "sender_id", 60, in.body());
        db.sql("insert into direct_messages(sender_id, recipient_id, body) values (?,?,?)")
                .params(me, other, in.body().trim()).update();
    }

    /** Puts a received message in front of the support team. */
    @PostMapping("/messages/report/{messageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void report(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID messageId) {
        UUID me = Current.id(jwt);
        record Row(UUID senderId, String body) {}
        Row row = db.sql("select sender_id, body from direct_messages where id = ? and recipient_id = ?")
                .params(messageId, me).query(Row.class).optional()
                .orElseThrow(() -> ApiException.notFound("Message"));
        UUID ticket = db.sql("insert into support_tickets(user_id, subject) values (?, 'Reported message') returning id")
                .param(me).query(UUID.class).single();
        db.sql("insert into ticket_messages(ticket_id, from_staff, body) values (?, false, ?)")
                .params(ticket, "From account " + row.senderId() + ": " + row.body()).update();
    }

    @PostMapping("/posts/{postId}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void postPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID postId, @RequestParam MultipartFile file)
            throws IOException {
        if (!db.sql("select exists(select 1 from posts where id = ? and author_id = ?) and not exists(select 1 from post_photos where post_id = ?)")
                .params(postId, Current.id(jwt), postId).query(Boolean.class).single()) {
            throw ApiException.bad("A photo cannot be added to this post");
        }
        db.sql("insert into post_photos(post_id, file_key) values (?,?)").params(postId, store(file)).update();
    }

    @GetMapping("/posts/{postId}/photo")
    ResponseEntity<byte[]> postPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID postId) {
        record Row(UUID groupId, String fileKey) {}
        Row row = db.sql("select p.group_id, f.file_key from post_photos f join posts p on p.id = f.post_id "
                + "where p.id = ? and not p.hidden").param(postId).query(Row.class).optional()
                .orElseThrow(() -> ApiException.notFound("Photo"));
        access.requireReadable(Current.id(jwt), row.groupId());
        return jpeg(row.fileKey());
    }

    @PostMapping("/groups/{groupId}/proposals/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void proposalPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id,
            @RequestParam MultipartFile file) throws IOException {
        access.require(Current.id(jwt), groupId, GroupAccess.Role.MEMBER);
        if (!db.sql("select exists(select 1 from proposals where id = ? and group_id = ?) and not exists(select 1 from proposal_photos where proposal_id = ?)")
                .params(id, groupId, id).query(Boolean.class).single()) {
            throw ApiException.bad("A photo cannot be added to this proposal");
        }
        db.sql("insert into proposal_photos(proposal_id, file_key) values (?,?)").params(id, store(file)).update();
    }

    @GetMapping("/groups/{groupId}/proposals/{id}/photo")
    ResponseEntity<byte[]> proposalPhoto(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId,
            @PathVariable UUID id) {
        access.require(Current.id(jwt), groupId, GroupAccess.Role.MEMBER);
        return jpeg(db.sql("select f.file_key from proposal_photos f join proposals p on p.id = f.proposal_id "
                + "where p.id = ? and p.group_id = ?").params(id, groupId).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Photo")));
    }

    private String store(MultipartFile file) throws IOException {
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        return key;
    }

    private ResponseEntity<byte[]> jpeg(String key) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(storage.get(key));
    }

    private record Offer(UUID groupId, UUID authorId) {}

    private Offer offer(UUID me, UUID postId) {
        Offer o = db.sql("select group_id, author_id from posts where id = ? and kind = 'EXCHANGE' and not hidden")
                .param(postId).query(Offer.class).optional().orElseThrow(() -> ApiException.notFound("Offer"));
        access.require(me, o.groupId(), GroupAccess.Role.MEMBER);
        return o;
    }

    /** The person who posted sees every request; others see only their own. */
    @GetMapping("/posts/{postId}/exchanges")
    List<Exchange> exchanges(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID postId) {
        UUID me = Current.id(jwt);
        boolean owner = offer(me, postId).authorId().equals(me);
        return db.sql("select e.id, e.requester_id, u.display_name as requester, e.message, e.status, "
                + "e.requester_id = :me as mine, cast(:owner as boolean) as own_post from exchange_requests e "
                + "join users u on u.id = e.requester_id where e.post_id = :p and (:owner or e.requester_id = :me) "
                + "order by e.created_at").param("me", me).param("owner", owner).param("p", postId)
                .query(Exchange.class).list();
    }

    @PostMapping("/posts/{postId}/exchanges")
    @ResponseStatus(HttpStatus.CREATED)
    void request(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID postId, @Valid @RequestBody Send in) {
        UUID me = Current.id(jwt);
        UUID author = offer(me, postId).authorId();
        if (author.equals(me)) throw ApiException.bad("This is your own offer");
        reachable(me, author);
        if (db.sql("insert into exchange_requests(post_id, requester_id, message) values (?,?,?) on conflict do nothing")
                .params(postId, me, in.body().trim()).update() == 0) {
            throw ApiException.bad("You have already asked");
        }
    }

    @PutMapping("/exchanges/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Answer in) {
        if (db.sql("update exchange_requests e set status = ? from posts p where p.id = e.post_id and e.id = ? "
                + "and p.author_id = ? and e.status in ('REQUESTED','ACCEPTED')")
                .params(in.status(), id, Current.id(jwt)).update() == 0) {
            throw ApiException.notFound("Request");
        }
    }
}
