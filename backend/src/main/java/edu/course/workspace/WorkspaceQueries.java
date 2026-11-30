package edu.course.workspace;

import edu.course.identity.Role;
import edu.course.shared.AuditAction;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
class WorkspaceQueries {
    private final JdbcClient db;

    WorkspaceQueries(JdbcClient db) {
        this.db = db;
    }

    record Context(long termId, String termName, String program, int changes, int results) {}

    record Entry(
            long id,
            OffsetDateTime occurredAt,
            AuditAction action,
            String actorName,
            String studentName,
            String courseCode,
            String courseName,
            String classCode,
            String detail) {}

    record Page(List<Entry> entries, boolean hasMore) {}

    Context context(long userId, Role role, long termId) {
        return db.sql(
                        """
                        SELECT t.id AS term_id, t.name AS term_name,
                          (SELECT concat(v.name,' · ',v.code) FROM student_program b JOIN program_version v ON v.id=b.version_id
                           WHERE b.student_id=:actor) AS program,
                          CASE WHEN :role='STUDENT' THEN
                            (SELECT count(*) FROM change_notice cn JOIN teaching_change tc ON tc.id=cn.change_id
                             JOIN meeting m ON m.id=tc.meeting_id JOIN section s ON s.id=m.section_id
                             WHERE cn.student_id=:actor AND cn.read_at IS NULL AND s.term_id=t.id) ELSE
                            (SELECT count(*) FROM teaching_change c JOIN meeting m ON m.id=c.meeting_id
                             JOIN section s ON s.id=m.section_id WHERE s.term_id=t.id AND c.status='PENDING'
                               AND (:role='ADMIN' OR s.teacher_id=:actor)) END AS changes,
                          CASE :role WHEN 'ADMIN' THEN
                            (SELECT count(*) FROM course_result r WHERE r.term_id=t.id AND r.status='SUBMITTED')
                            WHEN 'TEACHER' THEN
                            (SELECT count(*) FROM section s JOIN enrollment e ON e.section_id=s.id AND e.active
                             LEFT JOIN course_result r ON r.term_id=t.id AND r.student_id=e.student_id AND r.course_id=s.course_id
                             WHERE s.term_id=t.id AND s.teacher_id=:actor AND s.status IN ('PUBLISHED','CLOSED')
                               AND (r.id IS NULL OR r.status IN ('DRAFT','RETURNED'))) ELSE 0 END AS results
                        FROM term t WHERE t.id=:term
                        """)
                .param("actor", userId)
                .param("role", role.name())
                .param("term", termId)
                .query(Context.class)
                .optional()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "学期不存在"));
    }

    Page activity(
            long userId, Role role, Long termId, String search, AuditAction action, int page) {
        var entries =
                db.sql(
                                """
                                SELECT a.id,a.occurred_at,a.action,u.display_name AS actor_name,
                                       student.display_name AS student_name,c.code AS course_code,c.name AS course_name,
                                       s.class_code,a.detail
                                FROM activity a JOIN app_user u ON u.id=a.actor_id
                                LEFT JOIN app_user student ON student.id=a.subject_id
                                LEFT JOIN section s ON s.id=a.section_id LEFT JOIN course c ON c.id=s.course_id
                                WHERE (:role='ADMIN' OR a.actor_id=:user
                                    OR (:role='TEACHER' AND s.teacher_id=:user)
                                    OR (:role='STUDENT' AND a.subject_id=:user))
                                  AND (CAST(:term AS bigint) IS NULL OR coalesce(a.term_id,s.term_id)=:term)
                                  AND (CAST(:action AS text) IS NULL OR a.action=:action)
                                  AND (:search='' OR strpos(lower(concat_ws(' ',u.display_name,student.display_name,c.code,
                                      c.name,s.class_code,a.action,a.detail)),lower(:search))>0)
                                ORDER BY a.id DESC LIMIT 26 OFFSET :offset
                                """)
                        .param("role", role.name())
                        .param("user", userId)
                        .param("term", termId)
                        .param("search", search.strip())
                        .param("action", action == null ? null : action.name())
                        .param("offset", page * 25)
                        .query(Entry.class)
                        .list();
        boolean more = entries.size() > 25;
        return new Page(more ? entries.subList(0, 25) : entries, more);
    }
}
