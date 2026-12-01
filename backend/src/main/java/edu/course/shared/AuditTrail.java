package edu.course.shared;

import org.springframework.stereotype.Component;

@Component
public class AuditTrail {
    private final ActivityMapper mapper;

    AuditTrail(ActivityMapper mapper) {
        this.mapper = mapper;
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
        var entry = new ActivityEntity();
        entry.actorId = actorId;
        entry.action = action;
        entry.sectionId = sectionId;
        entry.subjectId = subjectId;
        entry.detail = detail;
        entry.termId = termId;
        mapper.insert(entry);
    }
}
