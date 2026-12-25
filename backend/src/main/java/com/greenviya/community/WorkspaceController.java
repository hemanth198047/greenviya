package com.greenviya.community;

import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.community.GroupAccess.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Apartment and neighbourhood collaboration: proposals, tasks, events, costs and shared items. Members only. */
@com.greenviya.common.AdultOnly
@RestController
@RequestMapping("/api/v1/groups/{groupId}")
public class WorkspaceController {
    public record Proposal(UUID id, String title, String details, String spaceDescription, Double estimatedBudget,
            String currency, String status, String approvedByName, LocalDate approvedOn, String approvalReference,
            int inFavour, int against, Boolean myVote) {}
    public record Task(UUID id, String title, LocalDate dueOn, UUID assigneeId, String assigneeName, String status) {}
    public record Event(UUID id, String title, OffsetDateTime startsAt, String meetingPoint, String safetyNotes,
            int attending, boolean going) {}
    public record Expense(UUID id, String paidByName, LocalDate spentOn, String description, double amount,
            String currency) {}
    public record Item(UUID id, UUID ownerId, String ownerName, String name, String category, UUID borrowerId,
            String borrowerName) {}
    public record Workspace(List<Proposal> proposals, List<Task> tasks, List<Event> events, List<Expense> expenses,
            List<Item> items) {}

    record NewProposal(@NotBlank @Size(max = 150) String title, @NotBlank @Size(max = 3000) String details,
            @Size(max = 500) String spaceDescription, @Min(0) Double estimatedBudget) {}
    record Vote(boolean inFavour) {}
    record Decision(@NotNull @Pattern(regexp = "APPROVED|DECLINED|OPEN") String status,
            @Size(max = 120) String approvedByName, LocalDate approvedOn, @Size(max = 200) String approvalReference) {}
    record NewTask(@NotBlank @Size(max = 200) String title, LocalDate dueOn) {}
    record TaskChange(@NotNull @Pattern(regexp = "TODO|DOING|DONE") String status, boolean assignToMe) {}
    record NewEvent(@NotBlank @Size(max = 150) String title, @NotNull OffsetDateTime startsAt,
            @Size(max = 200) String meetingPoint, @Size(max = 1000) String safetyNotes) {}
    record NewExpense(@NotNull LocalDate spentOn, @NotBlank @Size(max = 200) String description,
            @NotNull @Positive Double amount) {}
    record NewItem(@NotBlank @Size(max = 120) String name,
            @NotNull @Pattern(regexp = "TOOL|SEED|PLANT|COMPOST|OTHER") String category) {}

    private final JdbcClient db;
    private final GroupAccess access;
    private final Audit audit;

    public WorkspaceController(JdbcClient db, GroupAccess access, Audit audit) {
        this.db = db;
        this.access = access;
        this.audit = audit;
    }

    @GetMapping("/workspace")
    Workspace workspace(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId) {
        UUID me = Current.id(jwt);
        access.require(me, groupId, Role.MEMBER);
        var proposals = db.sql("""
                select p.id, p.title, p.details, p.space_description, p.estimated_budget, p.currency, p.status,
                  p.approved_by_name, p.approved_on, p.approval_reference,
                  (select count(*) from proposal_votes v where v.proposal_id = p.id and v.in_favour) as in_favour,
                  (select count(*) from proposal_votes v where v.proposal_id = p.id and not v.in_favour) as against,
                  (select v.in_favour from proposal_votes v where v.proposal_id = p.id and v.user_id = :u) as my_vote
                from proposals p where p.group_id = :g order by p.created_at desc""")
                .param("u", me).param("g", groupId).query(Proposal.class).list();
        var tasks = db.sql("select t.id, t.title, t.due_on, t.assignee_id, u.display_name as assignee_name, t.status "
                + "from group_tasks t left join users u on u.id = t.assignee_id where t.group_id = ? "
                + "order by t.status = 'DONE', t.due_on nulls last").param(groupId).query(Task.class).list();
        var events = db.sql("""
                select e.id, e.title, e.starts_at, e.meeting_point, e.safety_notes,
                  (select count(*) from event_rsvps r where r.event_id = e.id) as attending,
                  exists(select 1 from event_rsvps r where r.event_id = e.id and r.user_id = :u) as going
                from group_events e where e.group_id = :g and e.starts_at > now() - interval '1 day'
                order by e.starts_at""").param("u", me).param("g", groupId).query(Event.class).list();
        var expenses = db.sql("select x.id, u.display_name as paid_by_name, x.spent_on, x.description, x.amount, x.currency "
                + "from group_expenses x left join users u on u.id = x.paid_by where x.group_id = ? "
                + "order by x.spent_on desc").param(groupId).query(Expense.class).list();
        var items = db.sql("select i.id, i.owner_id, o.display_name as owner_name, i.name, i.category, i.borrower_id, "
                + "b.display_name as borrower_name from shared_items i join users o on o.id = i.owner_id "
                + "left join users b on b.id = i.borrower_id where i.group_id = ? order by i.name")
                .param(groupId).query(Item.class).list();
        return new Workspace(proposals, tasks, events, expenses, items);
    }

    @PostMapping("/proposals")
    @ResponseStatus(HttpStatus.CREATED)
    void propose(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody NewProposal p) {
        UUID me = member(jwt, groupId);
        db.sql("insert into proposals(group_id, author_id, title, details, space_description, estimated_budget, currency) "
                + "select ?,?,?,?,?,?, currency from profiles where user_id = ?")
                .params(groupId, me, p.title(), p.details(), p.spaceDescription(), p.estimatedBudget(), me).update();
    }

    @PutMapping("/proposals/{id}/vote")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void vote(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id,
            @RequestBody Vote v) {
        UUID me = member(jwt, groupId);
        int n = db.sql("insert into proposal_votes(proposal_id, user_id, in_favour) "
                + "select id, ?, ? from proposals where id = ? and group_id = ? and status = 'OPEN' "
                + "on conflict (proposal_id, user_id) do update set in_favour = excluded.in_favour")
                .params(me, v.inFavour(), id, groupId).update();
        if (n == 0) throw ApiException.bad("Voting is closed for this proposal");
    }

    /** Records a decision made by the property owner or association. It is not itself a legal approval. */
    @PutMapping("/proposals/{id}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id,
            @Valid @RequestBody Decision d) {
        UUID me = Current.id(jwt);
        access.require(me, groupId, Role.MODERATOR);
        if ("APPROVED".equals(d.status())
                && (d.approvedByName() == null || d.approvedByName().isBlank() || d.approvedOn() == null)) {
            throw ApiException.bad("Record who approved it and when");
        }
        need(db.sql("update proposals set status = ?, approved_by_name = ?, approved_on = ?, approval_reference = ? "
                + "where id = ? and group_id = ?")
                .params(d.status(), d.approvedByName(), d.approvedOn(), d.approvalReference(), id, groupId).update());
        audit.log(me, "PROPOSAL_" + d.status(), id.toString());
    }

    @PostMapping("/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    void addTask(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody NewTask t) {
        member(jwt, groupId);
        db.sql("insert into group_tasks(group_id, title, due_on) values (?,?,?)")
                .params(groupId, t.title(), t.dueOn()).update();
    }

    @PutMapping("/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeTask(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id,
            @Valid @RequestBody TaskChange c) {
        UUID me = member(jwt, groupId);
        need(db.sql("update group_tasks set status = ?, assignee_id = case when ? then ? else assignee_id end "
                + "where id = ? and group_id = ?").params(c.status(), c.assignToMe(), me, id, groupId).update());
    }

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    void addEvent(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody NewEvent e) {
        member(jwt, groupId);
        db.sql("insert into group_events(group_id, title, starts_at, meeting_point, safety_notes) values (?,?,?,?,?)")
                .params(groupId, e.title(), e.startsAt(), e.meetingPoint(), e.safetyNotes()).update();
    }

    @PutMapping("/events/{id}/rsvp")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rsvp(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id,
            @RequestParam boolean going) {
        UUID me = member(jwt, groupId);
        need(db.sql("select count(*) from group_events where id = ? and group_id = ?").params(id, groupId)
                .query(Integer.class).single());
        if (going) {
            db.sql("insert into event_rsvps(event_id, user_id) values (?,?) on conflict do nothing").params(id, me).update();
        } else {
            db.sql("delete from event_rsvps where event_id = ? and user_id = ?").params(id, me).update();
        }
    }

    @PostMapping("/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    void addExpense(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody NewExpense e) {
        UUID me = member(jwt, groupId);
        db.sql("insert into group_expenses(group_id, paid_by, spent_on, description, amount, currency) "
                + "select ?,?,?,?,?, currency from profiles where user_id = ?")
                .params(groupId, me, e.spentOn(), e.description(), e.amount(), me).update();
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    void addItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @Valid @RequestBody NewItem i) {
        UUID me = member(jwt, groupId);
        db.sql("insert into shared_items(group_id, owner_id, name, category) values (?,?,?,?)")
                .params(groupId, me, i.name(), i.category()).update();
    }

    /** borrow=true takes a free item; false returns it (by the borrower or the owner). */
    @PutMapping("/items/{id}/borrow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void borrow(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id,
            @RequestParam boolean borrow) {
        UUID me = member(jwt, groupId);
        int n = borrow
                ? db.sql("update shared_items set borrower_id = ? where id = ? and group_id = ? and borrower_id is null "
                        + "and owner_id <> ?").params(me, id, groupId, me).update()
                : db.sql("update shared_items set borrower_id = null where id = ? and group_id = ? "
                        + "and (borrower_id = ? or owner_id = ?)").params(id, groupId, me, me).update();
        if (n == 0) throw ApiException.bad("This item is not available for that");
    }

    @DeleteMapping("/items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId, @PathVariable UUID id) {
        UUID me = member(jwt, groupId);
        need(db.sql("delete from shared_items where id = ? and group_id = ? and owner_id = ?")
                .params(id, groupId, me).update());
    }

    private UUID member(Jwt jwt, UUID groupId) {
        UUID me = Current.id(jwt);
        access.require(me, groupId, Role.MEMBER);
        return me;
    }

    private static void need(int rows) {
        if (rows == 0) throw ApiException.notFound("Item");
    }

    public record Share(UUID userId, String name, double paid, double balance, String currency) {}

    /**
     * Each recorded expense shared equally by today's members, per currency. A positive balance means the group owes
     * that person. It is a guide: nothing is paid through Greenviya.
     */
    @GetMapping("/expenses/shares")
    List<Share> shares(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID groupId) {
        access.require(Current.id(jwt), groupId, Role.MEMBER);
        return db.sql("""
                with m as (select user_id from group_members where group_id = :g),
                  c as (select currency, sum(amount) as total from group_expenses
                    where group_id = :g and paid_by in (select user_id from m) group by currency)
                select u.id as user_id, u.display_name as name,
                  coalesce(sum(x.amount), 0)::float8 as paid,
                  round((coalesce(sum(x.amount), 0) - c.total / (select count(*) from m))::numeric, 2)::float8 as balance,
                  c.currency
                from c cross join m join users u on u.id = m.user_id
                left join group_expenses x on x.group_id = :g and x.paid_by = m.user_id and x.currency = c.currency
                group by u.id, u.display_name, c.currency, c.total order by c.currency, balance desc""")
                .param("g", groupId).query(Share.class).list();
    }
}
