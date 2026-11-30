package edu.course.progress;

import static edu.course.progress.ProgressModels.*;

import edu.course.shared.*;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class ProgressQueries {
    private final JdbcClient db;

    ProgressQueries(JdbcClient db) {
        this.db = db;
    }

    void requireTerm(long term) {
        if (!db.sql("SELECT EXISTS(SELECT FROM term WHERE id=?)")
                .param(term)
                .query(Boolean.class)
                .single()) {
            throw new DomainException(ErrorCode.NOT_FOUND, "学期不存在");
        }
    }

    List<Confirmed> confirmed(long student, long term) {
        return db.sql(
                        """
                        SELECT r.* FROM recognized_result r JOIN term t ON t.id=r.term_id JOIN term cutoff ON cutoff.id=?
                        WHERE r.student_id=? AND (t.starts_on,t.id)<=(cutoff.starts_on,cutoff.id)
                        ORDER BY t.starts_on DESC,t.id DESC,r.course_code
                        """)
                .params(term, student)
                .query(Confirmed.class)
                .list();
    }

    List<Studying> studying(long student, long term) {
        return db.sql(
                        """
                        SELECT s.id AS section_id,c.id AS course_id,c.code,c.name,s.class_code,c.credits,
                               coalesce(r.status='SUBMITTED',false) AS pending_confirmation
                        FROM enrollment e JOIN section s ON s.id=e.section_id JOIN course c ON c.id=s.course_id
                        LEFT JOIN course_result r ON r.term_id=s.term_id AND r.student_id=e.student_id AND r.course_id=s.course_id
                        WHERE e.student_id=? AND s.term_id=? AND e.active AND r.status IS DISTINCT FROM 'CONFIRMED'
                        ORDER BY c.code
                        """)
                .params(student, term)
                .query(Studying.class)
                .list();
    }
}
