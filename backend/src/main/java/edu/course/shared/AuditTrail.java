package edu.course.shared;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class AuditTrail {
    private final JdbcClient db;

    public AuditTrail(JdbcClient db) {
        this.db = db;
    }

    public void record(long actorId, AuditAction action, Long sectionId, Long subjectId, String detail) {
        db.sql("""
                INSERT INTO activity(actor_id, action, section_id, subject_id, detail)
                VALUES(?, ?, ?, ?, ?)
                """).param(actorId).param(action.name()).param(sectionId).param(subjectId).param(detail).update();
    }
}
