package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.academic.AcademicLocks;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
class StudentEnrollment {
    private final EnrollmentRepository repo;
    private final AcademicLocks locks;
    private final AuditTrail audit;

    StudentEnrollment(EnrollmentRepository repo, AcademicLocks locks, AuditTrail audit) {
        this.repo = repo;
        this.locks = locks;
        this.audit = audit;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page search(long student, Search search) {
        var matches = repo.search(student, search);
        return new Page(entries(student, search.termId(), matches.sections()), matches.total());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Entry> official(long student, long term) {
        return entries(student, term, repo.official(student, term));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Entry detail(long student, long section) {
        var target = repo.visible(student, section);
        return entries(student, target.termId(), List.of(target)).getFirst();
    }

    private List<Entry> entries(long student, long term, List<Section> sections) {
        if (sections.isEmpty()) return List.of();
        var ids = sections.stream().map(Section::id).toList();
        var meetings = repo.meetings(ids);
        var alerts = repo.alerts(student, ids);
        var profile = repo.profile(student);
        var refs = repo.references(student, term);
        var now = OffsetDateTime.now();
        return sections.stream()
                .map(
                        s ->
                                new Entry(
                                        s,
                                        meetings.getOrDefault(s.id(), List.of()),
                                        EnrollmentRules.check(
                                                s,
                                                profile,
                                                refs,
                                                alerts.getOrDefault(s.id(), List.of()),
                                                now)))
                .toList();
    }

    List<Category> gaps(long student, long term) {
        return repo.gaps(student, term);
    }

    List<Event> history(long student, long term) {
        return repo.history(student, term);
    }

    @Transactional
    public Receipt receipt(long student, long section) {
        lock(student, section);
        return repo.receipt(student, section);
    }

    private void lock(long student, long section) {
        locks.lockTermForSection(section, false);
        locks.lockStudent(student);
        locks.lockSection(section);
    }

    @Transactional
    public void setActive(long student, long section, boolean active) {
        lock(student, section);
        if (repo.receipt(student, section).active() == active) return;
        var s = repo.visible(student, section);
        var check =
                EnrollmentRules.check(
                        s,
                        repo.profile(student),
                        repo.references(student, s.termId()),
                        repo.alerts(student, List.of(section)).getOrDefault(section, List.of()),
                        OffsetDateTime.now());
        var blocks = active ? check.addBlocks() : check.dropBlocks();
        if (!blocks.isEmpty())
            throw new DomainException(ErrorCode.CONFLICT, blocks.getFirst().message(), blocks);
        if (active) repo.enroll(student, section);
        else repo.drop(student, section);
        audit.record(
                student,
                active ? AuditAction.ENROLL : AuditAction.DROP,
                section,
                student,
                (active ? "补选" : "退选") + "「" + s.name() + "」" + s.classCode() + " 班");
    }
}
