package edu.course.results;

import static edu.course.results.ResultModels.*;

import edu.course.academic.AcademicLocks;
import edu.course.progress.ProgressModels.Snapshot;
import edu.course.progress.ProgressService;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class ResultService {
    private final CourseResultMapper mapper;
    private final AcademicLocks locks;
    private final ProgressService progress;
    private final AuditTrail audit;

    public ResultService(
            CourseResultMapper mapper,
            AcademicLocks locks,
            ProgressService progress,
            AuditTrail audit) {
        this.mapper = mapper;
        this.locks = locks;
        this.progress = progress;
        this.audit = audit;
    }

    public List<Section> sections(long teacher, long term) {
        return mapper.sections(teacher, term);
    }

    public List<Roster> roster(long teacher, long section) {
        requireTeacher(teacher, section);
        return mapper.roster(teacher, section);
    }

    public List<Entry> entries(long term) {
        return mapper.entries(term);
    }

    public List<Change> history(long result, Long student) {
        if (student != null && !mapper.existsConfirmedForStudent(result, student)) {
            throw new DomainException(ErrorCode.NOT_FOUND, "未找到本人的已确认修读记录");
        }
        return mapper.history(result);
    }

    private void requireTeacher(long teacher, long section) {
        if (!mapper.isTeacherForSection(teacher, section)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "只能录入本人任课且有效的教学班");
        }
    }

    @Transactional
    public long teacherGrade(
            long teacher, long section, long student, Grade grade, boolean submit) {
        long term = locks.lockTermForSection(section, false);
        locks.lockStudent(student);
        requireTeacher(teacher, section);
        Long course = mapper.enrolledCourse(section, student);
        if (course == null) {
            throw new DomainException(ErrorCode.CONFLICT, "该学生不在当前有效名单中");
        }
        var status = submit ? Status.SUBMITTED : Status.DRAFT;
        long id = writeGrade(student, term, course, section, grade, status, false);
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
        if (!mapper.courseExists(input.courseId())) {
            throw new DomainException(ErrorCode.NOT_FOUND, "课程不存在");
        }
        Long section = mapper.enrolledSection(input.studentId(), input.termId(), input.courseId());
        long id =
                writeGrade(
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

    private long writeGrade(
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

    private Key lockResult(long id, Status expected) {
        Long student = mapper.findStudentId(id);
        if (student == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "修读结果不存在");
        }
        locks.lockStudent(student);
        var key = mapper.lockResult(id);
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
        mapper.confirm(key.id(), admin);
    }

    private void updateRecognition(Key key, Decision decision) {
        var d = decision == null ? new Decision(null, null, null, null) : decision;
        if (d.manualCategoryId() != null
                && !progress.categoryBelongsToStudent(key.studentId(), d.manualCategoryId())) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "人工认定节点不属于该学生当前培养方案");
        }
        String manualNote = clean(d.manualRuleNote());
        String pending = clean(d.pendingReason());
        var snapshots =
                progress.snapshotsFor(
                        key.studentId(), key.courseId(), d.manualCategoryId(), d.manualCredits(), manualNote);
        Snapshot primary =
                snapshots.stream().filter(s -> s.categoryId() != null).findFirst().orElse(null);
        Snapshot unmatched =
                snapshots.stream().filter(s -> s.categoryId() == null).findFirst().orElse(null);
        Snapshot version = snapshots.isEmpty() ? null : snapshots.getFirst();
        String unmatchedNote = unmatched == null ? null : unmatched.ruleNote();
        mapper.recognize(
                key.id(),
                version == null ? null : version.versionId(),
                version == null ? null : version.versionCode(),
                primary == null ? null : primary.categoryId(),
                primary == null ? null : primary.categoryPath(),
                primary == null ? null : primary.recognizedCredits(),
                primary == null ? unmatchedNote : primary.ruleNote(),
                pending != null
                        ? pending
                        : primary == null
                                ? "当前培养方案缺少对应规则，需教务核实或人工认定"
                                : null,
                d.manualCategoryId(),
                d.manualCredits(),
                manualNote);
        mapper.clearSnapshots(key.id());
        for (Snapshot snapshot : snapshots) mapper.insertSnapshot(key.id(), snapshot);
    }

    @Transactional
    public void sendBack(long admin, long id, String reason) {
        var key = lockResult(id, Status.SUBMITTED);
        mapper.sendBack(id, reason);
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
        var before = mapper.snapshotWithSnapshots(id);
        var g = correction.grade();
        mapper.correctGrade(id, g);
        var existing = mapper.manual(id);
        var decision =
                correction.decision() != null
                        ? correction.decision()
                        : new Decision(
                                existing.manualCategoryId(),
                                existing.manualCredits(),
                                existing.manualRuleNote(),
                                existing.pendingReason());
        updateRecognition(key, decision);
        var after = mapper.snapshotWithSnapshots(id);
        mapper.appendCorrection(id, admin, before, after, correction.reason().strip());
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
