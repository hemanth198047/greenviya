package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Care log, caretakers, replacements, survival reports and the pledged-to-surviving counts. */
@AdultOnly
@RestController
@RequestMapping("/api/v1/projects/{projectId}")
public class TreeLifecycleController {
    public record Event(String eventType, LocalDate doneOn, String note, String by) {}
    public record History(UUID caretakerId, String caretaker, String replacesTag, String replacedByTag, List<Event> events) {}
    record NewEvent(@NotNull @Pattern(regexp = "WATERED|MULCHED|FERTILIZED|PROTECTED|PRUNED|PEST_TREATED|OTHER") String eventType,
            @NotNull @PastOrPresent LocalDate doneOn, @Size(max = 500) String note) {}
    record Caretaker(UUID userId) {}
    record Replacement(@NotNull @PastOrPresent LocalDate plantedOn, @Size(max = 120) String speciesName) {}
    record TreeSeen(UUID id, LocalDate plantedOn) {}
    record CheckSeen(UUID treeId, LocalDate checkedOn, boolean alive) {}
    public record Period(int days, int cohort, int alive, int lost, int notChecked, Integer survivalPercent) {}
    record Ledger(@NotNull @Pattern(regexp = "PLEDGED|PURCHASED") String stage, @Min(1) @Max(1000000) int quantity,
            @NotNull @PastOrPresent LocalDate recordedOn, @NotBlank @Size(max = 200) String source) {}
    public record Stages(long pledged, long purchased, long planted, long verified, long surviving, long lost, long replaced) {}
    public record Person(UUID userId, String displayName) {}

    private final JdbcClient db;
    private final ProjectAccess access;
    private final Safeguards safeguards;

    public TreeLifecycleController(JdbcClient db, ProjectAccess access, Safeguards safeguards) {
        this.db = db;
        this.access = access;
        this.safeguards = safeguards;
    }

    private UUID participant(Jwt jwt, UUID projectId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        if (!access.participant(me, projectId)) throw ApiException.forbidden();
        return me;
    }

    private void requireTree(UUID projectId, UUID treeId) {
        if (!db.sql("select exists(select 1 from trees where id = ? and project_id = ?)").params(treeId, projectId)
                .query(Boolean.class).single()) throw ApiException.notFound("Tree");
    }

    @GetMapping("/trees/{treeId}/history")
    History history(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID treeId) {
        participant(jwt, projectId);
        requireTree(projectId, treeId);
        var events = db.sql("select e.event_type, e.done_on, e.note, u.display_name as by from tree_events e "
                + "left join users u on u.id = e.recorded_by where e.tree_id = ? order by e.done_on desc limit 200")
                .param(treeId).query(Event.class).list();
        record Links(UUID caretakerId, String caretaker, String replacesTag, String replacedByTag) {}
        var l = db.sql("select t.caretaker_id, u.display_name as caretaker, o.tag as replaces_tag, n.tag as replaced_by_tag "
                + "from trees t left join users u on u.id = t.caretaker_id left join trees o on o.id = t.replaces_tree_id "
                + "left join trees n on n.replaces_tree_id = t.id where t.id = ?").param(treeId).query(Links.class).single();
        return new History(l.caretakerId(), l.caretaker(), l.replacesTag(), l.replacedByTag(), events);
    }

    @PostMapping("/trees/{treeId}/events")
    @ResponseStatus(HttpStatus.CREATED)
    void event(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID treeId,
            @Valid @RequestBody NewEvent in) {
        UUID me = participant(jwt, projectId);
        requireTree(projectId, treeId);
        db.sql("insert into tree_events(tree_id, event_type, done_on, note, recorded_by) values (?,?,?,?,?)")
                .params(treeId, in.eventType(), in.doneOn(), in.note(), me).update();
    }

    /** People who can be named as caretakers: the team and registered volunteers. */
    @GetMapping("/people")
    List<Person> people(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        access.requireManager(Current.id(jwt), projectId);
        return db.sql("select id as user_id, display_name from users where id in ("
                + "select user_id from project_members where project_id = :p union "
                + "select s.user_id from signups s join activities a on a.id = s.activity_id "
                + "where a.project_id = :p and s.status = 'REGISTERED') order by display_name")
                .param("p", projectId).query(Person.class).list();
    }

    @PutMapping("/trees/{treeId}/caretaker")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void caretaker(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID treeId,
            @RequestBody Caretaker in) {
        access.requireManager(Current.id(jwt), projectId);
        requireTree(projectId, treeId);
        if (in.userId() != null && !access.participant(in.userId(), projectId)) {
            throw ApiException.bad("The caretaker has to take part in this project");
        }
        db.sql("update trees set caretaker_id = ? where id = ?").params(in.userId(), treeId).update();
    }

    /** A replacement is a new tree linked to the lost one, so neither is counted twice. */
    @PostMapping("/trees/{treeId}/replacement")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void replace(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID treeId,
            @Valid @RequestBody Replacement in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectId);
        db.sql("select id from projects where id = ? for update").param(projectId).query(UUID.class).single();
        record Old(UUID siteId, String tag, String speciesName, LocalDate plantedOn, Boolean alive, boolean replaced) {}
        Old old = db.sql("select t.site_id, t.tag, t.species_name, t.planted_on, (select alive from tree_checks c where c.tree_id = t.id "
                + "order by checked_on desc, created_at desc limit 1) as alive, "
                + "exists(select 1 from trees n where n.replaces_tree_id = t.id) as replaced from trees t where t.id = ? and t.project_id = ?")
                .params(treeId, projectId).query(Old.class).optional().orElseThrow(() -> ApiException.notFound("Tree"));
        if (!Boolean.FALSE.equals(old.alive())) throw ApiException.bad("Record the tree as dead before replacing it");
        if (old.replaced()) throw ApiException.bad("This tree already has a replacement");
        if (in.plantedOn().isBefore(old.plantedOn())) throw ApiException.bad("The replacement is dated before the original");
        long onSite = db.sql("select count(*) from trees where site_id = ?").param(old.siteId()).query(Long.class).single();
        safeguards.requirePlantable(projectId, old.siteId(), onSite + 1);
        String prefix = old.tag().replaceAll("-[0-9]+$", "");
        int last = db.sql("select coalesce(max(substring(tag from '-([0-9]+)$')::int), 0) from trees "
                + "where project_id = ? and regexp_replace(tag, '-[0-9]+$', '') = ?")
                .params(projectId, prefix).query(Integer.class).single();
        String species = in.speciesName() == null || in.speciesName().isBlank() ? old.speciesName() : in.speciesName().trim();
        db.sql("insert into trees(project_id, site_id, species_name, tag, planted_on, created_by, replaces_tree_id) values (?,?,?,?,?,?,?)")
                .params(projectId, old.siteId(), species, "%s-%04d".formatted(prefix, last + 1), in.plantedOn(), me, treeId).update();
    }

    /**
     * Survival at 30, 90 and 180 days, then yearly. A tree counts as alive at a milestone only if a check on or after
     * that day found it alive before the next milestone. Unchecked trees are reported as unknown, never as surviving.
     */
    @GetMapping("/survival")
    List<Period> survival(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        access.requireReadable(Current.id(jwt), projectId);
        var trees = db.sql("select id, planted_on from trees where project_id = ?").param(projectId).query(TreeSeen.class).list();
        var checks = db.sql("select c.tree_id, c.checked_on, c.alive from tree_checks c join trees t on t.id = c.tree_id "
                + "where t.project_id = ? order by c.checked_on, c.created_at").param(projectId).query(CheckSeen.class).list();
        return Survival.report(trees, checks, LocalDate.now());
    }

    @PostMapping("/ledger")
    @ResponseStatus(HttpStatus.CREATED)
    void ledger(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @Valid @RequestBody Ledger in) {
        access.requireManager(Current.id(jwt), projectId);
        db.sql("insert into tree_ledger(project_id, stage, quantity, recorded_on, source) values (?,?,?,?,?)")
                .params(projectId, in.stage(), in.quantity(), in.recordedOn(), in.source().trim()).update();
    }

    /** Verified means the latest check found it alive and was made by someone other than whoever registered it. */
    @GetMapping("/stages")
    Stages stages(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        access.requireReadable(Current.id(jwt), projectId);
        return db.sql("""
                with t as (select t.id, t.created_by, t.replaces_tree_id, c.alive, c.checked_by from trees t
                  left join lateral (select alive, checked_by from tree_checks x where x.tree_id = t.id
                    order by x.checked_on desc, x.created_at desc limit 1) c on true where t.project_id = :p)
                select
                  (select coalesce(sum(quantity), 0) from tree_ledger where project_id = :p and stage = 'PLEDGED') as pledged,
                  (select coalesce(sum(quantity), 0) from tree_ledger where project_id = :p and stage = 'PURCHASED') as purchased,
                  count(*) as planted,
                  count(*) filter (where alive and checked_by is distinct from created_by) as verified,
                  count(*) filter (where alive) as surviving,
                  count(*) filter (where alive = false) as lost,
                  count(replaces_tree_id) as replaced
                from t""").param("p", projectId).query(Stages.class).single();
    }
}
