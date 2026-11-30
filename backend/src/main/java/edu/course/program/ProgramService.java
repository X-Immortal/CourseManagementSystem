package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.academic.AcademicLocks;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

@Service
public class ProgramService {
    private final ProgramRepository programs;
    private final AcademicLocks locks;
    private final AuditTrail audit;

    public ProgramService(ProgramRepository programs, AcademicLocks locks, AuditTrail audit) {
        this.programs = programs;
        this.locks = locks;
        this.audit = audit;
    }

    public Attribution attribution(long studentId, long courseId, Long requestedCategory) {
        var attribution = programs.attribution(studentId, courseId);
        if (requestedCategory != null && !requestedCategory.equals(attribution.categoryId())) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "所选类别不属于该学生当前方案中的课程归属");
        }
        return attribution;
    }

    @Transactional
    public long publish(long actor, NewVersion input) {
        long id = programs.insertVersion(input);
        Set<Long> included = new HashSet<>();
        for (var category : input.categories()) insertCategory(id, null, category, included);
        audit.record(actor, AuditAction.PUBLISH_PROGRAM, null, null, "发布培养方案 " + input.code());
        return id;
    }

    private void insertCategory(long version, Long parent, NewCategory c, Set<Long> included) {
        long category = programs.insertCategory(version, parent, c);
        for (var item : c.courses()) {
            if (!included.add(item.courseId())) {
                throw new DomainException(ErrorCode.INVALID_INPUT, "同一课程在一个方案版本中只能归属一个类别");
            }
            programs.insertPoolCourse(version, category, item);
        }
        for (var child : c.children()) insertCategory(version, category, child, included);
    }

    @Transactional
    public void bind(long actor, long student, long version) {
        locks.lockStudent(student);
        programs.bind(student, version);
        audit.record(actor, AuditAction.BIND_PROGRAM, null, student, "绑定培养方案版本 " + version);
    }
}
