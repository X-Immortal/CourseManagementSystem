package edu.course.catalog;

import static edu.course.catalog.CatalogModels.*;
import static edu.course.shared.AuditAction.*;
import static edu.course.shared.ErrorCode.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import edu.course.academic.AcademicLocks;
import edu.course.shared.AuditTrail;
import edu.course.shared.DomainException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
class DirectoryService {
    private final TermMapper terms;
    private final CourseMapper courses;
    private final AcademicLocks locks;
    private final AuditTrail audit;

    DirectoryService(
            TermMapper terms, CourseMapper courses, AcademicLocks locks, AuditTrail audit) {
        this.terms = terms;
        this.courses = courses;
        this.locks = locks;
        this.audit = audit;
    }

    List<Term> terms() {
        return terms.selectList(
                Wrappers.<Term>lambdaQuery()
                        .orderByDesc(Term::getStartsOn)
                        .orderByDesc(Term::getId));
    }

    List<Course> courses() {
        return courses.selectList(Wrappers.<Course>lambdaQuery().orderByAsc(Course::getCode));
    }

    @Transactional
    public long saveTerm(long actor, Long id, TermForm input) {
        if (!input.enrollmentOpens().isBefore(input.enrollmentCloses())) {
            throw new DomainException(INVALID_INPUT, "补选结束时间必须晚于开始时间");
        }
        if (id != null) {
            locks.lockTerm(id);
            if (terms.lastScheduledWeek(id) > input.weekCount()) {
                throw new DomainException(CONFLICT, "已有教学班的课时超出新学期周数");
            }
        }
        Term term = new Term();
        term.id = id;
        term.name = input.name().strip();
        term.startsOn = input.startsOn();
        term.weekCount = input.weekCount();
        term.enrollmentOpens = input.enrollmentOpens();
        term.enrollmentCloses = input.enrollmentCloses();
        if (id == null) terms.insert(term);
        else terms.updateById(term);
        audit.recordForTerm(
                actor,
                id == null ? CREATE_TERM : UPDATE_TERM,
                term.id,
                null,
                term.name + " · 补选时段 " + term.enrollmentOpens + " 至 " + term.enrollmentCloses);
        return term.id;
    }

    @Transactional
    public long saveCourse(long actor, Long id, CourseForm input) {
        Course course = new Course();
        course.id = id;
        course.code = input.code().strip();
        course.name = input.name().strip();
        course.credits = input.credits();
        course.department = input.department().strip();
        course.category = input.category().strip();
        course.description = input.description().strip();
        if (id == null) courses.insert(course);
        else if (courses.updateById(course) == 0) throw new DomainException(NOT_FOUND, "课程不存在");
        audit.record(
                actor,
                id == null ? CREATE_COURSE : UPDATE_COURSE,
                null,
                null,
                course.code + " " + course.name);
        return course.id;
    }
}
