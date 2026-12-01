package edu.course.workspace;

import edu.course.identity.Role;
import edu.course.shared.AuditAction;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
class WorkspaceQueries {
    private final WorkspaceMapper mapper;

    WorkspaceQueries(WorkspaceMapper mapper) {
        this.mapper = mapper;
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
        var result = mapper.context(userId, role.name(), termId);
        if (result == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "学期不存在");
        }
        return result;
    }

    Page activity(
            long userId, Role role, Long termId, String search, AuditAction action, int page) {
        var entries =
                mapper.activity(
                        userId,
                        role.name(),
                        termId,
                        search == null ? "" : search.strip(),
                        action == null ? null : action.name(),
                        page * 25);
        boolean more = entries.size() > 25;
        return new Page(more ? entries.subList(0, 25) : entries, more);
    }
}
