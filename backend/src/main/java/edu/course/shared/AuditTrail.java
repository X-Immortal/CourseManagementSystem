package edu.course.shared;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class AuditTrail {
    private final JdbcClient db;

    public AuditTrail(JdbcClient db) {
        this.db = db;
    }

    public void record(
            long actorId, AuditAction action, Long sectionId, Long subjectId, String detail) {
        append(actorId, action, sectionId, subjectId, detail, null);
    }

    public void recordForTerm(
            long actorId, AuditAction action, long termId, Long subjectId, String detail) {
        append(actorId, action, null, subjectId, detail, termId);
    }

    public void record(
            long actorId,
            AuditAction action,
            Long sectionId,
            Long subjectId,
            String detail,
            long termId) {
        append(actorId, action, sectionId, subjectId, detail, termId);
    }

    private void append(
            long actorId,
            AuditAction action,
            Long sectionId,
            Long subjectId,
            String detail,
            Long termId) {
        db.sql(
                        """
                        INSERT INTO activity(actor_id, action, section_id, subject_id, detail, term_id)
                        VALUES(?, ?, ?, ?, ?, ?)
                        """)
                .param(actorId)
                .param(action.name())
                .param(sectionId)
                .param(subjectId)
                .param(detail)
                .param(termId)
                .update();
    }
}
