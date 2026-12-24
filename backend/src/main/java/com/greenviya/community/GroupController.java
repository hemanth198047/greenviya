package com.greenviya.community;

import com.greenviya.auth.Tokens;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.community.GroupAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@com.greenviya.common.AdultOnly
@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {
    public record Group(UUID id, String name, String description, String groupType, String locality,
            String visibility, int memberCount, String role) {}
    public record Member(UUID userId, String displayName, String role) {}
    record Input(@NotBlank @Size(max = 100) String name, @Size(max = 1000) String description,
            @NotNull @Pattern(regexp = "APARTMENT|NEIGHBOURHOOD|SCHOOL|COLLEGE|COMPANY|NGO|VILLAGE|CITY|CLUB|ENVIRONMENTAL") String groupType,
            @Size(max = 120) String locality, @NotNull @Pattern(regexp = "PUBLIC|PRIVATE") String visibility) {}
    record Join(@NotBlank String code) {}
    record RoleChange(@NotNull @Pattern(regexp = "MODERATOR|MEMBER") String role) {}

    private static final String SELECT = """
            select g.id, g.name, g.description, g.group_type, g.locality, g.visibility,
                   (select count(*) from group_members x where x.group_id = g.id) as member_count, m.role
            from groups g left join group_members m on m.group_id = g.id and m.user_id = :u
            """;

    private final JdbcClient db;
    private final GroupAccess access;
    private final Audit audit;

    public GroupController(JdbcClient db, GroupAccess access, Audit audit) {
        this.db = db;
        this.access = access;
        this.audit = audit;
    }

    /** The person's own groups first, then public groups matching the search. */
    @GetMapping
    List<Group> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(defaultValue = "") String q) {
        return db.sql(SELECT + """
                where (m.user_id is not null or (g.visibility = 'PUBLIC'
                       and not exists(select 1 from group_bans b where b.group_id = g.id and b.user_id = :u)))
                  and (lower(g.name) like :q or lower(coalesce(g.locality, '')) like :q)
                order by (m.user_id is null), g.name limit 100""")
                .param("u", Current.id(jwt)).param("q", "%" + q.trim().toLowerCase() + "%")
                .query(Group.class).list();
    }

    @GetMapping("/{id}")
    Group get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.requireReadable(Current.id(jwt), id);
        return db.sql(SELECT + " where g.id = :g").param("u", Current.id(jwt)).param("g", id)
                .query(Group.class).single();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Group create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Input in) {
        UUID id = db.sql("insert into groups(name, description, group_type, locality, visibility) "
                + "values (?,?,?,?,?) returning id")
                .params(in.name().trim(), in.description(), in.groupType(), in.locality(), in.visibility())
                .query(UUID.class).single();
        db.sql("insert into group_members(group_id, user_id, role) values (?,?,'OWNER')")
                .params(id, Current.id(jwt)).update();
        return get(jwt, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.OWNER);
        db.sql("delete from groups where id = ?").param(id).update();
        audit.log(Current.id(jwt), "GROUP_DELETE", id.toString());
    }

    /** Joins a public group. Private groups are joined with a code. */
    @PostMapping("/{id}/join")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void join(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, id);
        db.sql("insert into group_members(group_id, user_id, role) select id, ?, 'MEMBER' from groups "
                + "where id = ? and visibility = 'PUBLIC' on conflict do nothing").params(me, id).update();
    }

    /** Creates or replaces the join code. Anyone holding it can join until it is replaced. */
    @PostMapping("/{id}/join-code")
    Map<String, String> joinCode(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.MODERATOR);
        String code = Tokens.random().substring(0, 16);
        db.sql("update groups set join_code_hash = ? where id = ?").params(Tokens.sha256(code), id).update();
        return Map.of("code", code);
    }

    @PostMapping("/join-by-code")
    Map<String, UUID> joinByCode(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Join in) {
        UUID me = Current.id(jwt);
        UUID group = db.sql("select id from groups g where join_code_hash = ? and not exists("
                + "select 1 from group_bans b where b.group_id = g.id and b.user_id = ?)")
                .params(Tokens.sha256(in.code().trim()), me).query(UUID.class).optional()
                .orElseThrow(() -> ApiException.bad("This code is not valid"));
        db.sql("insert into group_members(group_id, user_id, role) values (?,?,'MEMBER') on conflict do nothing")
                .params(group, me).update();
        return Map.of("groupId", group);
    }

    @GetMapping("/{id}/members")
    List<Member> members(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        access.require(Current.id(jwt), id, Role.MEMBER);
        return db.sql("select u.id as user_id, u.display_name, m.role from group_members m join users u "
                + "on u.id = m.user_id where m.group_id = ? order by u.display_name").param(id)
                .query(Member.class).list();
    }

    @PutMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setRole(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID userId,
            @Valid @RequestBody RoleChange change) {
        access.require(Current.id(jwt), id, Role.OWNER);
        if (db.sql("update group_members set role = ? where group_id = ? and user_id = ? and role <> 'OWNER'")
                .params(change.role(), id, userId).update() == 0) {
            throw ApiException.notFound("Member");
        }
    }

    /** Leaving, or removal by a moderator. ban=true also stops the person rejoining. */
    @DeleteMapping("/{id}/members/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID userId,
            @RequestParam(defaultValue = "false") boolean ban) {
        UUID me = Current.id(jwt);
        boolean leaving = me.equals(userId);
        Role mine = access.require(me, id, leaving ? Role.MEMBER : Role.MODERATOR);
        Role theirs = access.role(userId, id);
        if (theirs == null) throw ApiException.notFound("Member");
        if (theirs == Role.OWNER) throw ApiException.bad("The owner cannot leave or be removed; delete the group instead");
        if (!leaving && theirs.ordinal() >= mine.ordinal()) throw ApiException.forbidden();
        db.sql("delete from group_members where group_id = ? and user_id = ?").params(id, userId).update();
        if (ban && !leaving) {
            db.sql("insert into group_bans(group_id, user_id) values (?,?) on conflict do nothing")
                    .params(id, userId).update();
            audit.log(me, "GROUP_BAN", id + " " + userId);
        }
    }
}
