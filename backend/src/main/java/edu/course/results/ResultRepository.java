package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.program.ProgramModels.Attribution;
import edu.course.shared.*;

import org.springframework.stereotype.Repository;

import java.math.BigDecimal;

@Repository
class ResultRepository {
    private final CourseResultMapper mapper;

    ResultRepository(CourseResultMapper mapper) {
        this.mapper = mapper;
    }

    long enrolledCourse(long section, long student) {
        Long course = mapper.enrolledCourse(section, student);
        if (course == null) {
            throw new DomainException(ErrorCode.CONFLICT, "该学生不在当前有效名单中");
        }
        return course;
    }

    long writeGrade(
            long student,
            long term,
            long course,
            Long section,
            Grade grade,
            Status status,
            boolean direct) {
        Long id = mapper.writeGrade(student, term, course, section, grade, status, direct);
        if (id == null) {
            throw new DomainException(ErrorCode.CONFLICT, "该次修读已提交或确认，请刷新核对处理状态");
        }
        return id;
    }

    Long enrolledSection(long student, long term, long course) {
        if (!mapper.courseExists(course)) {
            throw new DomainException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        return mapper.enrolledSection(student, term, course);
    }

    long studentForResult(long id) {
        Long studentId = mapper.findStudentId(id);
        if (studentId == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "修读结果不存在");
        }
        return studentId;
    }

    Key lockResult(long id) {
        return mapper.lockResult(id);
    }

    void confirm(Key key, long admin) {
        mapper.confirm(key.id(), admin);
    }

    void recognize(long id, Attribution rule, BigDecimal credits, String note, String pending) {
        mapper.recognize(id, rule, credits, note, pending);
    }

    void sendBack(long id, String reason) {
        mapper.sendBack(id, reason);
    }

    String snapshot(long id) {
        return mapper.snapshot(id);
    }

    void correctGrade(long id, Grade g) {
        mapper.correctGrade(id, g);
    }

    void appendCorrection(long id, long admin, String before, String reason) {
        mapper.appendCorrection(id, admin, before, reason.strip());
    }
}
