package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ResultQueries {
    private final JdbcClient db;

    public ResultQueries(JdbcClient db) {
        this.db = db;
    }

    public List<Section> sections(long teacher, long term) {
        return db.sql(
                        """
                        SELECT s.id,c.code,c.name,s.class_code FROM section s JOIN course c ON c.id=s.course_id
                        WHERE s.teacher_id=? AND s.term_id=? AND s.status IN ('PUBLISHED','CLOSED') ORDER BY c.code,s.class_code
                        """)
                .params(teacher, term)
                .query(Section.class)
                .list();
    }

    void requireTeacher(long teacher, long section) {
        if (!db.sql(
                        """
                        SELECT EXISTS(SELECT FROM section WHERE id=? AND teacher_id=? AND status IN ('PUBLISHED','CLOSED'))
                        """)
                .params(section, teacher)
                .query(Boolean.class)
                .single()) {
            throw new DomainException(ErrorCode.FORBIDDEN, "只能录入本人任课且有效的教学班");
        }
    }

    public List<Roster> roster(long teacher, long section) {
        requireTeacher(teacher, section);
        return db.sql(
                        """
                        SELECT e.student_id,u.username,u.display_name AS student_name,r.id AS result_id,r.status,
                               r.score,r.grade_label,r.passed,r.review_note
                        FROM enrollment e JOIN section s ON s.id=e.section_id JOIN app_user u ON u.id=e.student_id
                        LEFT JOIN course_result r ON r.student_id=e.student_id AND r.term_id=s.term_id AND r.course_id=s.course_id
                        WHERE e.active AND s.id=? AND s.teacher_id=? ORDER BY u.username
                        """)
                .params(section, teacher)
                .query(Roster.class)
                .list();
    }

    public List<Entry> entries(long term) {
        return db.sql(
                        """
                        SELECT r.id,r.student_id,r.course_id,r.section_id,r.status,r.score,r.grade_label,r.passed,
                               r.review_note,r.version_code,r.category_path,r.recognized_credits,r.rule_note,r.pending_reason,
                               r.confirmed_name,r.confirmed_at,u.display_name AS student_name,coalesce(r.course_code,c.code) AS course_code,
                               coalesce(r.course_name,c.name) AS course_name,coalesce(r.class_code,s.class_code) AS class_code
                        FROM course_result r JOIN app_user u ON u.id=r.student_id JOIN course c ON c.id=r.course_id
                        LEFT JOIN section s ON s.id=r.section_id WHERE r.term_id=?
                        ORDER BY CASE WHEN r.status='SUBMITTED' THEN 0 ELSE 1 END,u.username,c.code
                        """)
                .param(term)
                .query(Entry.class)
                .list();
    }

    public List<Change> history(long result, Long student) {
        if (student != null
                && !db.sql(
                                """
                                SELECT EXISTS(SELECT FROM course_result WHERE id=? AND student_id=? AND status='CONFIRMED')
                                """)
                        .params(result, student)
                        .query(Boolean.class)
                        .single()) {
            throw new DomainException(ErrorCode.NOT_FOUND, "未找到本人的已确认修读记录");
        }
        return db.sql(
                        """
                        SELECT id,result_id,(before_value->>'score')::numeric AS before_score,before_value->>'grade_label' AS before_grade,
                        (before_value->>'passed')::boolean AS before_passed,(before_value->>'recognized_credits')::numeric AS before_credits,
                        before_value->>'version_code' AS before_version,before_value->>'category_path' AS before_category,before_value->>'rule_note' AS before_rule,
                        before_value->>'pending_reason' AS before_pending,
                        (after_value->>'score')::numeric AS after_score,after_value->>'grade_label' AS after_grade,
                        (after_value->>'passed')::boolean AS after_passed,(after_value->>'recognized_credits')::numeric AS after_credits,
                        after_value->>'version_code' AS after_version,after_value->>'category_path' AS after_category,after_value->>'rule_note' AS after_rule,
                        after_value->>'pending_reason' AS after_pending,reason,corrected_name,corrected_at
                        FROM result_correction WHERE result_id=? ORDER BY id DESC
                        """)
                .param(result)
                .query(Change.class)
                .list();
    }
}
