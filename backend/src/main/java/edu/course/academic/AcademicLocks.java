package edu.course.academic;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.stereotype.Component;

@Component
public class AcademicLocks {
    private final AcademicLockMapper mapper;

    AcademicLocks(AcademicLockMapper mapper) {
        this.mapper = mapper;
    }

    public long lockTermForSection(long sectionId, boolean exclusive) {
        Long id =
                exclusive
                        ? mapper.lockTermForSectionExclusive(sectionId)
                        : mapper.lockTermForSectionShare(sectionId);
        return require(id, "教学班不存在");
    }

    public void lockTerm(long termId) {
        require(mapper.lockTerm(termId), "学期不存在");
    }

    public void lockStudent(long studentId) {
        require(mapper.lockStudent(studentId), "学生不存在");
    }

    public void lockSection(long sectionId) {
        require(mapper.lockSection(sectionId), "教学班不存在");
    }

    private static long require(Long id, String message) {
        if (id == null) throw new DomainException(ErrorCode.NOT_FOUND, message);
        return id;
    }
}
