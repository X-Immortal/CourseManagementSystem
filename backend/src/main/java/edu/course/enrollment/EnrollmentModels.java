package edu.course.enrollment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class EnrollmentModels {
    private EnrollmentModels() {}
    public enum TimeKind { FIXED, FLEXIBLE, UNSCHEDULED }
    public enum SectionStatus { DRAFT, PUBLISHED, CLOSED, CANCELLED }
    public enum Source { SELF, ASSIGNED }
    public record Section(long id, long courseId, String code, String name, BigDecimal credits,
            String department, String category, String description, String classCode, String teacher,
            String campus, int capacity, int occupied, String requiredMajor, Integer requiredYear,
            Instant addDeadline, Instant dropDeadline, Instant opens, Instant closes, TimeKind timeKind,
            SectionStatus status, String syllabus, String assessment, String calendar, Instant contentUpdatedAt,
            Source source) {}
    public record Slot(long sectionId, long meetingId, int week, int weekday, int firstPeriod,
            int lastPeriod, String room, Long changeId) {}
    public record Overlap(long sectionId, String course, Source source, int weekday, int firstPeriod,
            int lastPeriod, List<Integer> weeks) {}
    public record Check(List<String> restrictions, List<String> warnings, List<Overlap> conflicts,
            List<String> dropRestrictions) {}
    public record Entry(Section section, List<Slot> slots, Check check) {}
    public record Notice(long id, long sectionId, String name, String kind, String weeks, int weekday,
            int firstPeriod, int lastPeriod, String room, Integer newWeekday, Integer newFirstPeriod,
            Integer newLastPeriod, String newRoom, String reason, Instant decidedAt, boolean unread) {}
    public record Event(long id, String action, String detail, Instant occurredAt) {}
    public record Workspace(List<Entry> entries, List<Notice> notices, Instant checkedAt) {}
}
