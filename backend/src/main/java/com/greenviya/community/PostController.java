package com.greenviya.community;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.community.GroupAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@com.greenviya.common.AdultOnly
@RestController
@RequestMapping("/api/v1")
public class PostController {
    public record Post(UUID id, UUID groupId, String groupName, UUID authorId, String authorName, String kind,
            String body, OffsetDateTime createdAt, int likes, boolean liked, int commentCount, boolean following) {}
    public record Comment(UUID id, UUID authorId, String authorName, String body, OffsetDateTime createdAt) {}
    record NewPost(@NotNull @Pattern(regexp = "UPDATE|QUESTION|ANNOUNCEMENT|EXCHANGE") String kind,
            @NotBlank @Size(max = 4000) String body) {}
    record NewComment(@NotBlank @Size(max = 2000) String body) {}

    /** Content from people the viewer blocked, or who blocked the viewer, is left out. */
    static final String NOT_BLOCKED = " not exists(select 1 from blocks bl where "
            + "(bl.blocker_id = :u and bl.blocked_id = %1$s) or (bl.blocked_id = :u and bl.blocker_id = %1$s)) ";

    private static final String SELECT = """
            select p.id, p.group_id, g.name as group_name, p.author_id, u.display_name as author_name, p.kind, p.body,
              p.created_at,
              (select count(*) from post_likes l where l.post_id = p.id) as likes,
              exists(select 1 from post_likes l where l.post_id = p.id and l.user_id = :u) as liked,
              (select count(*) from comments c where c.post_id = p.id and not c.hidden) as comment_count,
              exists(select 1 from follows f where f.follower_id = :u and f.followed_id = p.author_id) as following
            from posts p join groups g on g.id = p.group_id join users u on u.id = p.author_id
            where not p.hidden and""" + NOT_BLOCKED.formatted("p.author_id");

    private final JdbcClient db;
    private final GroupAccess access;
    private final Safety safety;

    private final com.greenviya.notification.NotificationService notifications;

    public PostController(JdbcClient db, GroupAccess access, Safety safety, com.greenviya.notification.NotificationService notifications) {
        this.notifications = notifications;
        this.db = db;
        this.access = access;
        this.safety = safety;
    }

    /** Posts from the viewer's groups; followingOnly narrows to people they follow. */
    @GetMapping("/feed")
    List<Post> feed(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "false") boolean followingOnly) {
        String sql = SELECT + " and exists(select 1 from group_members m where m.group_id = p.group_id and m.user_id = :u)";
        if (followingOnly) sql += " and exists(select 1 from follows f where f.follower_id = :u and f.followed_id = p.author_id)";
        return db.sql(sql + " order by p.created_at desc limit 50").param("u", Current.id(jwt)).query(Post.class).list();
    }

    @GetMapping("/groups/{groupId}/posts")
    List<Post> posts(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId) {
        access.requireReadable(Current.id(jwt), groupId);
        return db.sql(SELECT + " and p.group_id = :g order by p.created_at desc limit 100")
                .param("u", Current.id(jwt)).param("g", groupId).query(Post.class).list();
    }

    @PostMapping("/groups/{groupId}/posts")
    @ResponseStatus(HttpStatus.CREATED)
    void create(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody NewPost in) {
        UUID me = Current.id(jwt);
        access.require(me, groupId, "ANNOUNCEMENT".equals(in.kind()) ? Role.MODERATOR : Role.MEMBER);
        safety.check(me, "posts", "author_id", 10, in.body());
        boolean duplicate = db.sql("select exists(select 1 from posts where author_id = ? and body = ? "
                + "and created_at > now() - interval '1 day')").params(me, in.body().trim()).query(Boolean.class).single();
        if (duplicate) throw ApiException.bad("You already posted this today");
        db.sql("insert into posts(group_id, author_id, kind, body) values (?,?,?,?)")
                .params(groupId, me, in.kind(), in.body().trim()).update();
        if ("ANNOUNCEMENT".equals(in.kind())) announce(me, groupId, in.body().trim());
    }

    private void announce(UUID author, UUID groupId, String body) {
        String title = "Announcement in " + db.sql("select name from groups where id = ?").param(groupId)
                .query(String.class).single();
        String text = body.length() > 200 ? body.substring(0, 200) + "…" : body;
        String key = "announce:" + UUID.randomUUID();
        db.sql("select m.user_id from group_members m where m.group_id = :g and m.user_id <> :a and not exists("
                + "select 1 from blocks b where (b.blocker_id = m.user_id and b.blocked_id = :a) "
                + "or (b.blocker_id = :a and b.blocked_id = m.user_id)) limit 2000")
                .param("g", groupId).param("a", author).query(UUID.class).list()
                .forEach(user -> notifications.add(user, "COMMUNITY", title, text, key));
    }

    @DeleteMapping("/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        record Row(UUID groupId, UUID authorId) {}
        Row row = db.sql("select group_id, author_id from posts where id = ?").param(id).query(Row.class)
                .optional().orElseThrow(() -> ApiException.notFound("Post"));
        if (!row.authorId().equals(me)) access.require(me, row.groupId(), Role.MODERATOR);
        db.sql("delete from posts where id = ?").param(id).update();
    }

    @PutMapping("/posts/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void like(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        visiblePost(Current.id(jwt), id, Role.MEMBER);
        db.sql("insert into post_likes(post_id, user_id) values (?,?) on conflict do nothing")
                .params(id, Current.id(jwt)).update();
    }

    @DeleteMapping("/posts/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unlike(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("delete from post_likes where post_id = ? and user_id = ?").params(id, Current.id(jwt)).update();
    }

    @GetMapping("/posts/{id}/comments")
    List<Comment> comments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        visiblePost(Current.id(jwt), id, null);
        return db.sql("select c.id, c.author_id, u.display_name as author_name, c.body, c.created_at from comments c "
                + "join users u on u.id = c.author_id where c.post_id = :p and not c.hidden and"
                + NOT_BLOCKED.formatted("c.author_id") + "order by c.created_at limit 200")
                .param("p", id).param("u", Current.id(jwt)).query(Comment.class).list();
    }

    @PostMapping("/posts/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    void comment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewComment in) {
        UUID me = Current.id(jwt);
        visiblePost(me, id, Role.MEMBER);
        safety.check(me, "comments", "author_id", 60, in.body());
        db.sql("insert into comments(post_id, author_id, body) values (?,?,?)").params(id, me, in.body().trim()).update();
    }

    @PutMapping("/users/{id}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void follow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        if (me.equals(id)) throw ApiException.bad("You cannot follow yourself");
        db.sql("insert into follows(follower_id, followed_id) select :u, id from users where id = :t and"
                + NOT_BLOCKED.formatted(":t") + "on conflict do nothing").param("u", me).param("t", id).update();
    }

    @DeleteMapping("/users/{id}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void unfollow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("delete from follows where follower_id = ? and followed_id = ?").params(Current.id(jwt), id).update();
    }

    /** minimum == null means read access is enough. */
    private void visiblePost(UUID me, UUID postId, Role minimum) {
        UUID group = db.sql("select group_id from posts p where p.id = :p and not p.hidden and"
                + NOT_BLOCKED.formatted("p.author_id")).param("p", postId).param("u", me).query(UUID.class)
                .optional().orElseThrow(() -> ApiException.notFound("Post"));
        if (minimum == null) access.requireReadable(me, group);
        else access.require(me, group, minimum);
    }

    /** Only the author may change words; moderators can remove a post but not rewrite it. */
    @PutMapping("/posts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewComment in) {
        UUID me = Current.id(jwt);
        visiblePost(me, id, Role.MEMBER);
        if (db.sql("update posts set body = ?, edited_at = now() where id = ? and author_id = ? and not hidden")
                .params(in.body().trim(), id, me).update() == 0) throw ApiException.notFound("Post");
    }

    @PutMapping("/comments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editComment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewComment in) {
        UUID me = Current.id(jwt);
        UUID post = db.sql("select post_id from comments where id = ? and author_id = ? and not hidden").params(id, me)
                .query(UUID.class).optional().orElseThrow(() -> ApiException.notFound("Comment"));
        visiblePost(me, post, Role.MEMBER);
        db.sql("update comments set body = ?, edited_at = now() where id = ?").params(in.body().trim(), id).update();
    }
}
