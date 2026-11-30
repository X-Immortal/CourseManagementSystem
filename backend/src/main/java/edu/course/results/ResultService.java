package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.academic.AcademicLocks;
import edu.course.program.ProgramService;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class ResultService {
    private final ResultRepository results;
    private final AcademicLocks locks;
    private final ProgramService programs;
    private final ResultQueries query;
    private final AuditTrail audit;

    public ResultService(
            ResultRepository results,
            AcademicLocks locks,
            ProgramService programs,
            ResultQueries query,
            AuditTrail audit) {
        this.results = results;
        this.locks = locks;
        this.programs = programs;
        this.query = query;
        this.audit = audit;
    }

    @Transactional
    public long teacherGrade(
            long teacher, long section, long student, Grade grade, boolean submit) {
        long term = locks.lockTermForSection(section, false);
        locks.lockStudent(student);
        query.requireTeacher(teacher, section);
        long course = results.enrolledCourse(section, student);
        var status = submit ? Status.SUBMITTED : Status.DRAFT;
        long id = results.writeGrade(student, term, course, section, grade, status, false);
        audit.record(
                teacher,
                submit ? AuditAction.SUBMIT_RESULT : AuditAction.SAVE_RESULT,
                section,
                student,
                (submit ? "提交" : "暂存") + "修读结果 " + id,
                term);
        return id;
    }

    @Transactional
    public long register(long admin, Register input) {
        locks.lockTerm(input.termId());
        locks.lockStudent(input.studentId());
        Long section = results.enrolledSection(input.studentId(), input.termId(), input.courseId());
        long id =
                results.writeGrade(
                        input.studentId(),
                        input.termId(),
                        input.courseId(),
                        section,
                        input.grade(),
                        Status.SUBMITTED,
                        true);
        finish(
                admin,
                new Key(
                        id,
                        input.studentId(),
                        input.termId(),
                        input.courseId(),
                        section,
                        Status.SUBMITTED),
                input.decision());
        audit.record(
                admin,
                AuditAction.REGISTER_RESULT,
                section,
                input.studentId(),
                "直接登记并确认修读结果 " + id,
                input.termId());
        return id;
    }

    private Key lockResult(long id, Status expected) {
        long student = results.studentForResult(id);
        locks.lockStudent(student);
        var key = results.lockResult(id);
        if (key.status() != expected)
            throw new DomainException(ErrorCode.CONFLICT, "当前成绩状态不允许此操作，请刷新核对");
        return key;
    }

    @Transactional
    public void confirm(long admin, long id, Decision decision) {
        var key = lockResult(id, Status.SUBMITTED);
        finish(admin, key, decision);
        audit.record(
                admin,
                AuditAction.CONFIRM_RESULT,
                key.sectionId(),
                key.studentId(),
                "确认修读结果 " + id,
                key.termId());
    }

    private void finish(long admin, Key key, Decision decision) {
        updateRecognition(key, decision);
        results.confirm(key, admin);
    }

    private void updateRecognition(Key key, Decision decision) {
        var d = decision == null ? new Decision(null, null, null, null) : decision;
        var rule = programs.attribution(key.studentId(), key.courseId(), d.categoryId());
        String pending = clean(d.pendingReason());
        if (rule.categoryId() == null && pending == null) pending = "当前方案未配置此课程的归属";
        if (d.credits() != null
                && clean(d.ruleNote()) == null
                && (rule.credits() == null || d.credits().compareTo(rule.credits()) != 0)) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "调整认定学分时须填写规则依据");
        }
        BigDecimal credits = d.credits() == null ? rule.credits() : d.credits();
        String note = clean(d.ruleNote()) == null ? rule.ruleNote() : clean(d.ruleNote());
        results.recognize(key.id(), rule, credits, note, pending);
    }

    @Transactional
    public void sendBack(long admin, long id, String reason) {
        var key = lockResult(id, Status.SUBMITTED);
        results.sendBack(id, reason);
        audit.record(
                admin,
                AuditAction.RETURN_RESULT,
                key.sectionId(),
                key.studentId(),
                "退回修读结果 " + id + " · " + reason,
                key.termId());
    }

    @Transactional
    public void correct(long admin, long id, Correction correction) {
        var key = lockResult(id, Status.CONFIRMED);
        var before = results.snapshot(id);
        var g = correction.grade();
        results.correctGrade(id, g);
        if (correction.decision() != null) updateRecognition(key, correction.decision());
        results.appendCorrection(id, admin, before, correction.reason());
        audit.record(
                admin,
                AuditAction.CORRECT_RESULT,
                key.sectionId(),
                key.studentId(),
                "更正修读结果 " + id + " · " + correction.reason(),
                key.termId());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
