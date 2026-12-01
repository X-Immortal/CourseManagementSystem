package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
class EnrollmentRepository {
    private final EnrollmentMapper mapper;

    EnrollmentRepository(EnrollmentMapper mapper) {
        this.mapper = mapper;
    }

    record Matches(List<Section> sections, long total) {}

    Matches search(long student, Search q) {
        var filter = new EnrollmentMapper.SearchFilter(q);
        long total = mapper.countSearch(student, filter);
        long offset = (long) (q.pageNumber() - 1) * q.pageSize();
        var rows = mapper.searchSections(student, filter, q.pageSize(), offset);
        return new Matches(rows, total);
    }

    List<Section> official(long student, long term) {
        return mapper.official(student, term);
    }

    Section visible(long student, long section) {
        var result = mapper.visible(student, section);
        if (result == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "教学班不存在或未开放查看");
        }
        return result;
    }

    Student profile(long student) {
        return mapper.profile(student);
    }

    List<Reference> references(long student, long term) {
        return mapper.references(student, term);
    }

    List<Category> gaps(long student, long term) {
        return mapper.gaps(student, term);
    }

    Map<Long, List<Meeting>> meetings(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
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

    Map<Long, List<ScheduleAlert>> alerts(long student, List<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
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

    Receipt receipt(long student, long section) {
        var source = mapper.findActiveSource(student, section);
        return new Receipt(section, source != null, source);
    }

    void enroll(long student, long section) {
        mapper.enroll(student, section);
    }

    void drop(long student, long section) {
        mapper.dropActive(student, section);
    }

    List<Long> withdraw(long section) {
        return mapper.withdraw(section);
    }

    List<Event> history(long student, long term) {
        return mapper.history(student, term);
    }
}
