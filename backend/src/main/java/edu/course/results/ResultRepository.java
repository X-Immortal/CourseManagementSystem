package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.program.ProgramModels.Attribution;
import edu.course.shared.*;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

@Repository
class ResultRepository {
    private final JdbcClient db;

    ResultRepository(JdbcClient db) {
        this.db = db;
    }

    long enrolledCourse(long section, long student) {
        return db.sql(
                        """
                        SELECT s.course_id FROM enrollment e JOIN section s ON s.id=e.section_id
                        WHERE e.section_id=? AND e.student_id=? AND e.active
                        """)
                .params(section, student)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new DomainException(ErrorCode.CONFLICT, "该学生不在当前有效名单中"));
    }

    long writeGrade(
            long student,
            long term,
            long course,
            Long section,
            Grade grade,
            Status status,
            boolean direct) {
        return db.sql(
                        """
                        INSERT INTO course_result(student_id,term_id,course_id,section_id,score,grade_label,passed,status)
                        VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(student_id,term_id,course_id) DO UPDATE
                        SET section_id=excluded.section_id,score=excluded.score,grade_label=excluded.grade_label,
                            passed=excluded.passed,status=excluded.status,review_note=''
                        WHERE course_result.status IN ('DRAFT','RETURNED') OR (? AND course_result.status='SUBMITTED')
                        RETURNING id
                        """)
                .param(student)
                .param(term)
                .param(course)
                .param(section)
                .param(grade.score())
                .param(grade.gradeLabel())
                .param(grade.passed())
                .param(status.name())
                .param(direct)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new DomainException(ErrorCode.CONFLICT, "该次修读已提交或确认，请刷新核对处理状态"));
    }

    Long enrolledSection(long student, long term, long course) {
        if (!db.sql("SELECT EXISTS(SELECT FROM course WHERE id=?)")
                .param(course)
                .query(Boolean.class)
                .single()) {
            throw new DomainException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return db.sql(
                        """
                        SELECT s.id FROM enrollment e JOIN section s ON s.id=e.section_id
                        WHERE e.active AND e.student_id=? AND s.term_id=? AND s.course_id=?
                        """)
                .params(student, term, course)
                .query(Long.class)
                .optional()
                .orElse(null);
    }

    long studentForResult(long id) {
        return db.sql("SELECT student_id FROM course_result WHERE id=?")
                .param(id)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "修读结果不存在"));
    }

    Key lockResult(long id) {
        return db.sql("SELECT * FROM course_result WHERE id=? FOR UPDATE")
                .param(id)
                .query(Key.class)
                .single();
    }

    void confirm(Key key, long admin) {
        db.sql(
                        """
                        UPDATE course_result r SET status='CONFIRMED',course_code=c.code,course_name=c.name,
                            term_name=t.name,class_code=(SELECT class_code FROM section WHERE id=r.section_id),
                            catalog_credits=c.credits,confirmed_by=u.id,confirmed_name=u.display_name,confirmed_at=now()
                        FROM course c,term t,app_user u WHERE c.id=r.course_id AND t.id=r.term_id AND u.id=? AND r.id=?
                        """)
                .params(admin, key.id())
                .update();
    }

    void recognize(long id, Attribution rule, BigDecimal credits, String note, String pending) {
        db.sql(
                        """
                        UPDATE course_result SET version_id=?,version_code=?,category_id=?,category_path=?,
                            recognized_credits=?,rule_note=?,pending_reason=? WHERE id=?
                        """)
                .param(rule.versionId())
                .param(rule.versionCode())
                .param(rule.categoryId())
                .param(rule.categoryPath())
                .param(credits)
                .param(note)
                .param(pending)
                .param(id)
                .update();
    }

    void sendBack(long id, String reason) {
        db.sql("UPDATE course_result SET status='RETURNED',review_note=? WHERE id=?")
                .params(reason.strip(), id)
                .update();
    }

    String snapshot(long id) {
        return db.sql("SELECT to_jsonb(r)::text FROM course_result r WHERE id=?")
                .param(id)
                .query(String.class)
                .single();
    }

    void correctGrade(long id, Grade g) {
        db.sql("UPDATE course_result SET score=?,grade_label=?,passed=? WHERE id=?")
                .param(g.score())
                .param(g.gradeLabel())
                .param(g.passed())
                .param(id)
                .update();
    }

    void appendCorrection(long id, long admin, String before, String reason) {
        db.sql(
                        """
                        INSERT INTO result_correction(result_id,before_value,after_value,reason,corrected_by,corrected_name)
                        SELECT r.id,?::jsonb,to_jsonb(r),?,u.id,u.display_name FROM course_result r JOIN app_user u ON u.id=?
                        WHERE r.id=?
                        """)
                .params(before, reason.strip(), admin, id)
                .update();
    }
}
