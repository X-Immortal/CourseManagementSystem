package edu.course.enrollment;

import edu.course.academic.EnrollmentSource;
import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;
import edu.course.shared.AuditAction;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

final class EnrollmentRecords {
    private EnrollmentRecords() {}

    record Search(
            @Positive long termId,
            String keyword,
            String code,
            String name,
            String teacher,
            String campus,
            String department,
            String category,
            @Positive Long categoryId,
            @Positive Long courseId,
            @Min(1) @Max(7) Integer weekday,
            @Min(1) @Max(12) Integer period,
            Boolean hideFull,
            Boolean hideConflict,
            @Min(1) Integer page,
            @Min(1) @Max(100) Integer size) {
        int pageNumber() {
            return page == null ? 1 : page;
        }

        int pageSize() {
            return size == null ? 10 : size;
        }
    }

    record Section(
            long id,
            long termId,
            long courseId,
            String code,
            String name,
            BigDecimal credits,
            String department,
            String category,
            String description,
            String teacher,
            String classCode,
            String campus,
            int capacity,
            int occupied,
            String requiredMajor,
            Integer requiredYear,
            OffsetDateTime opens,
            OffsetDateTime closes,
            OffsetDateTime addDeadline,
            OffsetDateTime dropDeadline,
            TimeKind timeKind,
            SectionStatus status,
            EnrollmentSource source,
            String syllabus,
            String assessment,
            String calendar,
            OffsetDateTime contentUpdatedAt) {}

    record Meeting(
            long meetingId,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks,
            String room,
            Long changeId) {}

    enum ScheduleKind {
        CONFLICT,
        CAMPUS_TRANSFER
    }

    record ScheduleAlert(
            ScheduleKind kind,
            long sectionId,
            String name,
            String classCode,
            EnrollmentSource source,
            String campus,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks) {}

    enum ReasonKind {
        NOT_OPEN,
        WINDOW_NOT_STARTED,
        WINDOW_ENDED,
        ADD_DEADLINE,
        DROP_DEADLINE,
        MAJOR,
        ENTRY_YEAR,
        SAME_COURSE,
        FULL,
        CONFLICT,
        ASSIGNED,
        REQUIRED,
        UNKNOWN_TIME
    }

    record Reason(ReasonKind kind, String message) {}

    record Check(
            List<Reason> addBlocks,
            List<Reason> dropBlocks,
            List<Reason> warnings,
            List<ScheduleAlert> schedule) {}

    record Entry(Section section, List<Meeting> meetings, Check check) {}

    record Page(List<Entry> items, long total) {}

    record Student(String major, Integer entryYear) {}

    record Reference(long id, long courseId, String name, String classCode, TimeKind timeKind) {}

    record Category(long id, String name) {}

    record Receipt(long sectionId, boolean active, EnrollmentSource source) {}

    record Event(
            long id,
            AuditAction action,
            String name,
            String code,
            String classCode,
            String detail,
            OffsetDateTime occurredAt) {}
}
