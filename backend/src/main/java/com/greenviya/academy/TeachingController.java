package com.greenviya.academy;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import com.greenviya.common.Experts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Course writing by listed experts, assignments with feedback from the author, and learning paths. */
@RestController
@RequestMapping("/api/v1/academy")
public class TeachingController {
    record NewCourse(@NotBlank @Size(max = 120) String title, @NotNull @Pattern(regexp = "BEGINNER|INTERMEDIATE|ADVANCED") String level,
            @NotBlank @Size(max = 500) String summary) {}
    record NewLesson(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 8000) String body,
            @Pattern(regexp = "https://[^\\s]{1,300}") String videoUrl) {}
    record NewQuestion(@NotBlank @Size(max = 300) String question, @NotNull @Size(min = 2, max = 5) List<@NotBlank @Size(max = 150) String> options,
            int correct) {}
    record NewAssignment(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 2000) String instructions) {}
    record Text(@NotBlank @Size(max = 4000) String body) {}
    public record Assignment(UUID id, String title, String instructions, String body, String feedback) {}
    public record Submission(UUID assignmentId, String title, UUID userId, String learner, String body, String feedback) {}
    public record Mine(UUID id, String title, boolean published) {}
    record NewPath(@NotBlank @Size(max = 120) String title, @NotBlank @Size(max = 500) String summary,
            @NotNull @Size(min = 2, max = 20) List<@NotNull UUID> courseIds) {}
    public record Step(UUID id, String title, boolean finished) {}
    public record Path(UUID id, String title, String summary, List<Step> courses) {}

    private final JdbcClient db;
    private final Experts experts;

    public TeachingController(JdbcClient db, Experts experts) {
        this.db = db;
        this.experts = experts;
    }

    @GetMapping("/teaching")
    List<Mine> mine(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("select id, title, published from courses where author_id = ? order by title").param(Current.id(jwt))
                .query(Mine.class).list();
    }

    /** New courses stay hidden until the author publishes them. */
    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    UUID create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewCourse in) {
        UUID me = Current.id(jwt);
        experts.require(me);
        UUID id = UUID.randomUUID();
        db.sql("insert into courses(id, slug, title, level, summary, review_status, author_id, published) "
                + "values (?,?,?,?,?, 'EXPERT_REVIEWED', ?, false)")
                .params(id, "c-" + id, in.title().trim(), in.level(), in.summary().trim(), me).update();
        return id;
    }

    @PostMapping("/courses/{id}/lessons")
    @ResponseStatus(HttpStatus.CREATED)
    void lesson(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewLesson in) {
        own(jwt, id);
        db.sql("insert into lessons(course_id, position, title, body, video_url) values (:c, "
                + "(select coalesce(max(position), 0) + 1 from lessons where course_id = :c), :t, :b, :v)")
                .param("c", id).param("t", in.title().trim()).param("b", in.body().trim()).param("v", in.videoUrl()).update();
    }

    @PostMapping("/courses/{id}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    void question(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewQuestion in) {
        own(jwt, id);
        if (in.correct() < 0 || in.correct() >= in.options().size() || in.options().stream().anyMatch(o -> o.contains("|"))) {
            throw ApiException.bad("Choose which answer is right, and do not use the | character");
        }
        db.sql("insert into quiz_questions(course_id, position, question, options, correct_index) values (:c, "
                + "(select coalesce(max(position), 0) + 1 from quiz_questions where course_id = :c), :q, :o, :i)")
                .param("c", id).param("q", in.question().trim()).param("o", String.join("|", in.options()))
                .param("i", in.correct()).update();
    }

    @PutMapping("/courses/{id}/published")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publish(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody boolean published) {
        own(jwt, id);
        if (published && db.sql("select count(*) from lessons where course_id = ?").param(id).query(Integer.class).single() == 0) {
            throw ApiException.bad("Add a lesson first");
        }
        db.sql("update courses set published = ? where id = ?").params(published, id).update();
    }

    @PostMapping("/courses/{id}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    void assignment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewAssignment in) {
        own(jwt, id);
        db.sql("insert into assignments(course_id, title, instructions) values (?,?,?)")
                .params(id, in.title().trim(), in.instructions().trim()).update();
    }

    @GetMapping("/courses/{id}/assignments")
    List<Assignment> assignments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return db.sql("select a.id, a.title, a.instructions, s.body, s.feedback from assignments a "
                + "join courses c on c.id = a.course_id and (c.published or c.author_id = :u) "
                + "left join assignment_submissions s on s.assignment_id = a.id and s.user_id = :u "
                + "where a.course_id = :c order by a.title").param("u", Current.id(jwt)).param("c", id)
                .query(Assignment.class).list();
    }

    @PutMapping("/assignments/{id}/submission")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void submit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Text in) {
        int saved = db.sql("""
                insert into assignment_submissions(assignment_id, user_id, body)
                select a.id, :u, :b from assignments a join courses c on c.id = a.course_id where a.id = :a and c.published
                on conflict (assignment_id, user_id) do update set body = excluded.body, feedback = null, submitted_at = now()""")
                .param("u", Current.id(jwt)).param("b", in.body().trim()).param("a", id).update();
        if (saved == 0) throw ApiException.notFound("Assignment");
    }

    /** Only the course author reads what learners sent. */
    @GetMapping("/courses/{id}/submissions")
    List<Submission> submissions(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        own(jwt, id);
        return db.sql("select s.assignment_id, a.title, s.user_id, u.display_name as learner, s.body, s.feedback "
                + "from assignment_submissions s join assignments a on a.id = s.assignment_id join users u on u.id = s.user_id "
                + "where a.course_id = ? order by s.feedback is not null, s.submitted_at").param(id).query(Submission.class).list();
    }

    @PutMapping("/assignments/{id}/feedback/{learner}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void feedback(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID learner, @Valid @RequestBody Text in) {
        int saved = db.sql("update assignment_submissions s set feedback = ? from assignments a, courses c "
                + "where s.assignment_id = ? and s.user_id = ? and a.id = s.assignment_id and c.id = a.course_id and c.author_id = ?")
                .params(in.body().trim(), id, learner, Current.id(jwt)).update();
        if (saved == 0) throw ApiException.notFound("Submission");
    }

    @GetMapping("/paths")
    List<Path> paths(@AuthenticationPrincipal Jwt jwt) {
        UUID me = Current.id(jwt);
        record Head(UUID id, String title, String summary) {}
        return db.sql("select id, title, summary from learning_paths order by title").query(Head.class).list().stream()
                .map(p -> new Path(p.id(), p.title(), p.summary(), db.sql("""
                        select c.id, c.title, exists(select 1 from quiz_attempts a where a.course_id = c.id and a.user_id = ?
                                 and a.score * 100 >= a.total * 70) as finished
                        from learning_path_courses l join courses c on c.id = l.course_id and c.published
                        where l.path_id = ? order by l.position""").params(me, p.id()).query(Step.class).list()))
                .toList();
    }

    @PostMapping("/paths")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void path(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody NewPath in) {
        UUID me = Current.id(jwt);
        experts.require(me);
        UUID id = UUID.randomUUID();
        db.sql("insert into learning_paths(id, title, summary, author_id) values (?,?,?,?)")
                .params(id, in.title().trim(), in.summary().trim(), me).update();
        int position = 0;
        for (UUID course : in.courseIds().stream().distinct().toList()) {
            int added = db.sql("insert into learning_path_courses(path_id, course_id, position) "
                    + "select ?, id, ? from courses where id = ? and published").params(id, ++position, course).update();
            if (added == 0) throw ApiException.notFound("Course");
        }
    }

    private void own(Jwt jwt, UUID course) {
        if (!db.sql("select exists(select 1 from courses where id = ? and author_id = ?)")
                .params(course, Current.id(jwt)).query(Boolean.class).single()) throw ApiException.notFound("Course");
    }

    @PutMapping("/courses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody NewCourse in) {
        own(jwt, id);
        db.sql("update courses set title = ?, level = ?, summary = ? where id = ?")
                .params(in.title().trim(), in.level(), in.summary().trim(), id).update();
    }

    @PutMapping("/courses/{id}/lessons/{lessonId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void editLesson(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID lessonId,
            @Valid @RequestBody NewLesson in) {
        own(jwt, id);
        if (db.sql("update lessons set title = ?, body = ?, video_url = ? where id = ? and course_id = ?")
                .params(in.title().trim(), in.body().trim(), in.videoUrl(), lessonId, id).update() == 0) {
            throw com.greenviya.common.ApiException.notFound("Lesson");
        }
    }
}
