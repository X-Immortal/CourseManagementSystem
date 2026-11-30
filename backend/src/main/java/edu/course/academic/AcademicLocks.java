package edu.course.academic;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class AcademicLocks {
    private final JdbcClient db;

    public AcademicLocks(JdbcClient db) {
        this.db = db;
    }

    public long lockTermForSection(long sectionId, boolean exclusive) {
        String lock = exclusive ? " FOR UPDATE OF t" : " FOR SHARE OF t";
        return requireId(
                "SELECT t.id FROM term t JOIN section s ON s.term_id=t.id WHERE s.id=?" + lock,
                sectionId,
                "教学班不存在");
    }

    public void lockTerm(long termId) {
        requireId("SELECT id FROM term WHERE id=? FOR UPDATE", termId, "学期不存在");
    }

    public void lockStudent(long studentId) {
        requireId(
                "SELECT id FROM app_user WHERE id=? AND role='STUDENT' FOR UPDATE",
                studentId,
                "学生不存在");
    }

    public void lockSection(long sectionId) {
        requireId("SELECT id FROM section WHERE id=? FOR UPDATE", sectionId, "教学班不存在");
    }

    private long requireId(String sql, long id, String message) {
        return db.sql(sql)
                .param(id)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, message));
    }
}
