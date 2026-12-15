package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.academic.AcademicLocks;
import edu.course.progress.ProgressService;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
class StudentEnrollment {
    private final EnrollmentMapper mapper;
    private final AcademicLocks locks;
    private final AuditTrail audit;
    private final ProgressService progress;

    StudentEnrollment(
            EnrollmentMapper mapper,
            AcademicLocks locks,
            AuditTrail audit,
            ProgressService progress) {
        this.mapper = mapper;
        this.locks = locks;
        this.audit = audit;
        this.progress = progress;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public FilterOptions filterOptions(long term) {
        return new FilterOptions(
                mapper.campuses(term), mapper.departments(term), mapper.categories(term));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page search(long student, Search search) {
        List<Long> categoryCourseIds = null;
        if (search.categoryId() != null) {
            categoryCourseIds = progress.gapCourseIds(student, search.termId(), search.categoryId());
        }
        var matches = mapper.search(student, search, categoryCourseIds);
        return new Page(entries(student, search.termId(), matches.getRecords()), matches.getTotal());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Entry> official(long student, long term) {
        return entries(student, term, mapper.official(student, term));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Entry detail(long student, long section) {
        var target = requireVisible(student, section);
        return entries(student, target.termId(), List.of(target)).getFirst();
    }

    private Section requireVisible(long student, long section) {
        var result = mapper.visible(student, section);
        if (result == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "教学班不存在或未开放查看");
        }
        return result;
    }

    private List<Entry> entries(long student, long term, List<Section> sections) {
        if (sections.isEmpty()) return List.of();
        var ids = sections.stream().map(Section::id).toList();
        var courseIds = sections.stream().map(Section::courseId).distinct().toList();
        var meetings = meetingsBySection(ids);
        var alerts = alertsBySection(student, ids);
        var prior = priorStudiesByCourse(student, term, courseIds);
        var attributions = progress.attributions(student, courseIds);
        var profile = mapper.profile(student);
        var refs = mapper.references(student, term);
        var now = OffsetDateTime.now();
        return sections.stream()
                .map(
                        s -> {
                            var history = prior.getOrDefault(s.courseId(), List.of());
                            return new Entry(
                                    s,
                                    meetings.getOrDefault(s.id(), List.of()),
                                    EnrollmentRules.check(
                                            s,
                                            profile,
                                            refs,
                                            alerts.getOrDefault(s.id(), List.of()),
                                            history,
                                            now),
                                    history,
                                    attributions.getOrDefault(s.courseId(), List.of()));
                        })
                .toList();
    }

    private Map<Long, List<Meeting>> meetingsBySection(List<Long> ids) {
        var result = new HashMap<Long, List<Meeting>>();
        for (var row : mapper.meetings(ids)) {
            result.computeIfAbsent(row.sectionId(), ignored -> new ArrayList<>())
                    .add(
                            new Meeting(
                                    row.meetingId(),
                                    row.weekday(),
                                    row.firstPeriod(),
                                    row.lastPeriod(),
                                    row.weeks() == null ? List.of() : List.of(row.weeks()),
                                    row.room(),
                                    row.changeId()));
        }
        return result;
    }

    private Map<Long, List<ScheduleAlert>> alertsBySection(long student, List<Long> ids) {
        var result = new HashMap<Long, List<ScheduleAlert>>();
        for (var row : mapper.alerts(student, ids)) {
            result.computeIfAbsent(row.sectionId(), ignored -> new ArrayList<>())
                    .add(
                            new ScheduleAlert(
                                    row.kind(),
                                    row.referenceId(),
                                    row.name(),
                                    row.classCode(),
                                    row.source(),
                                    row.campus(),
                                    row.weekday(),
                                    row.firstPeriod(),
                                    row.lastPeriod(),
                                    row.weeks() == null ? List.of() : List.of(row.weeks())));
        }
        return result;
    }

    private Map<Long, List<PriorStudy>> priorStudiesByCourse(
            long student, long term, List<Long> courseIds) {
        var result = new HashMap<Long, List<PriorStudy>>();
        for (var row : mapper.priorStudies(student, term, courseIds)) {
            result.computeIfAbsent(row.courseId(), ignored -> new ArrayList<>())
                    .add(
                            new PriorStudy(
                                    row.termId(),
                                    row.termName(),
                                    row.passed()));
        }
        return result;
    }

    List<Category> gaps(long student, long term) {
        return progress.gaps(student, term).stream()
                .map(g -> new Category(g.id(), g.name()))
                .toList();
    }

    List<Event> history(long student, long term) {
        return mapper.history(student, term);
    }

    @Transactional
    public Receipt receipt(long student, long section) {
        lock(student, section);
        return currentReceipt(student, section);
    }

    private Receipt currentReceipt(long student, long section) {
        var source = mapper.findActiveSource(student, section);
        return new Receipt(section, source != null, source);
    }

    private void lock(long student, long section) {
        locks.lockTermForSection(section, false);
        locks.lockStudent(student);
        locks.lockSection(section);
    }

    @Transactional
    public void setActive(long student, long section, boolean active) {
        lock(student, section);
        if (currentReceipt(student, section).active() == active) return;
        var s = requireVisible(student, section);
        var check =
                EnrollmentRules.check(
                        s,
                        mapper.profile(student),
                        mapper.references(student, s.termId()),
                        alertsBySection(student, List.of(section))
                                .getOrDefault(section, List.of()),
                        OffsetDateTime.now());
        var blocks = active ? check.addBlocks() : check.dropBlocks();
        if (!blocks.isEmpty())
            throw new DomainException(ErrorCode.CONFLICT, blocks.getFirst().message(), blocks);
        if (active) mapper.enroll(student, section);
        else mapper.dropActive(student, section);
        audit.record(
                student,
                active ? AuditAction.ENROLL : AuditAction.DROP,
                section,
                student,
                (active ? "补选" : "退选") + "「" + s.name() + "」" + s.classCode() + " 班");
    }
}
