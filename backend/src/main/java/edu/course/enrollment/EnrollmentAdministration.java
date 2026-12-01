package edu.course.enrollment;

import edu.course.shared.AuditAction;
import edu.course.shared.AuditTrail;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EnrollmentAdministration {
    private final EnrollmentMapper mapper;
    private final AuditTrail audit;

    public EnrollmentAdministration(EnrollmentMapper mapper, AuditTrail audit) {
        this.mapper = mapper;
        this.audit = audit;
    }

    /** 停开事务已持有学期排他锁和教学班锁。 */
    @Transactional(propagation = Propagation.MANDATORY)
    public int withdrawSection(long actorId, long sectionId, String reason) {
        var students = mapper.withdraw(sectionId);
        for (long student : students)
            audit.record(
                    actorId, AuditAction.ADMIN_CANCEL_SECTION_DROP, sectionId, student, reason);
        return students.size();
    }
}
