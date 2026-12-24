package com.greenviya.academy;

import com.greenviya.common.ApiException;
import com.greenviya.common.Current;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Courses, lesson progress, quizzes and certificates of completion. */
@RestController
@RequestMapping("/api/v1/academy")
public class AcademyController {
    private static final int PASS_PERCENT = 70;

    public record Course(UUID id, String title, String level, String summary, String reviewStatus, int lessons,
            int completed, Integer bestScore, int questions) {}
    public record Lesson(UUID id, String title, String body, String videoUrl, boolean completed) {}
    public record Question(UUID id, String question, List<String> options) {}
    public record Certificate(String learner, String course, OffsetDateTime passedAt) {}
    public record Detail(Course course, List<Lesson> lessons, List<Question> quiz, Certificate certificate) {}
    record Answers(List<Integer> answers) {}
    public record Score(int score, int total, boolean passed) {}

    private static final String COURSE = """
            select c.id, c.title, c.level, c.summary, c.review_status,
              (select count(*) from lessons l where l.course_id = c.id) as lessons,
              (select count(*) from lessons l join lesson_progress p on p.lesson_id = l.id
                 where l.course_id = c.id and p.user_id = :u) as completed,
              (select max(score) from quiz_attempts a where a.course_id = c.id and a.user_id = :u) as best_score,
              (select count(*) from quiz_questions q where q.course_id = c.id) as questions
            from courses c
            """;

    private final JdbcClient db;

    public AcademyController(JdbcClient db) { this.db = db; }

    @GetMapping("/courses")
    List<Course> courses(@AuthenticationPrincipal Jwt jwt) {
        return db.sql(COURSE + " where c.published or c.author_id = :u order by c.title").param("u", Current.id(jwt)).query(Course.class).list();
    }

    @GetMapping("/courses/{id}")
    Detail course(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID me = Current.id(jwt);
        Course course = find(me, id);
        List<Lesson> lessons = db.sql("select l.id, l.title, l.body, l.video_url, p.user_id is not null as completed from lessons l "
                + "left join lesson_progress p on p.lesson_id = l.id and p.user_id = ? where l.course_id = ? "
                + "order by l.position").params(me, id).query(Lesson.class).list();
        // Correct answers stay on the server.
        List<Question> quiz = db.sql("select id, question, options from quiz_questions where course_id = ? order by position")
                .param(id).query((rs, n) -> new Question(rs.getObject("id", UUID.class), rs.getString("question"),
                        Arrays.asList(rs.getString("options").split("\\|")))).list();
        Certificate certificate = null;
        if (course.completed() == course.lessons()) {
            certificate = db.sql("""
                    select u.display_name as learner, c.title as course, min(a.created_at) as passed_at
                    from quiz_attempts a join users u on u.id = a.user_id join courses c on c.id = a.course_id
                    where a.user_id = ? and a.course_id = ? and a.score * 100 >= a.total * ?
                    group by u.display_name, c.title""")
                    .params(me, id, PASS_PERCENT).query(Certificate.class).optional().orElse(null);
        }
        return new Detail(course, lessons, quiz, certificate);
    }

    @PutMapping("/lessons/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void complete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        db.sql("insert into lesson_progress(user_id, lesson_id) select ?, id from lessons where id = ? "
                + "on conflict do nothing").params(Current.id(jwt), id).update();
    }

    @PostMapping("/courses/{id}/quiz")
    Score quiz(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody Answers in) {
        List<Integer> correct = db.sql("select correct_index from quiz_questions where course_id = ? order by position")
                .param(id).query(Integer.class).list();
        if (correct.isEmpty()) throw ApiException.notFound("Quiz");
        if (in.answers() == null || in.answers().size() != correct.size()) throw ApiException.bad("Answer every question");
        int score = 0;
        for (int i = 0; i < correct.size(); i++) {
            if (correct.get(i).equals(in.answers().get(i))) score++;
        }
        db.sql("insert into quiz_attempts(user_id, course_id, score, total) values (?,?,?,?)")
                .params(Current.id(jwt), id, score, correct.size()).update();
        return new Score(score, correct.size(), score * 100 >= correct.size() * PASS_PERCENT);
    }

    private Course find(UUID me, UUID id) {
        return db.sql(COURSE + " where c.id = :id and (c.published or c.author_id = :u)").param("u", me).param("id", id).query(Course.class).optional()
                .orElseThrow(() -> ApiException.notFound("Course"));
    }
}
