package edu.course.schoolsync;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

public final class SchoolSyncModels {
    private SchoolSyncModels() {}

    public record StartSyncResponse(
            long runId,
            String status,
            String sourceMode,
            String authStartUrl) {}

    public record SourceStatus(
            String key,
            String label,
            String status,
            int count,
            String detail) {}

    public record SyncRunView(
            long runId,
            String status,
            String sourceMode,
            String currentTermCode,
            String catalogTermCode,
            boolean termPublished,
            List<SourceStatus> sources,
            String errorMessage,
            OffsetDateTime createdAt,
            OffsetDateTime finishedAt) {}

    public record SyncStatusView(
            String dataMode,
            String sourceMode,
            Long activeRunId,
            Long currentTermId,
            String currentTermCode,
            String catalogTermCode,
            boolean termPublished,
            OffsetDateTime syncedAt,
            Map<String, Object> profileSummary,
            List<SourceStatus> sources) {}

    public record ParsedMeeting(
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks,
            String room) {}

    public record StudentProfile(
            String name,
            String college,
            String major,
            Integer gradeYear) {}

    public record RawTimetableRow(
            String externalSectionKey,
            String courseCode,
            String courseName,
            String classCode,
            BigDecimal credits,
            String teacher,
            String campus,
            String rawSchedule,
            String department,
            String category,
            String selectType) {}

    public record RawTranscriptRow(
            String termCode,
            String courseCode,
            String courseName,
            BigDecimal credits,
            BigDecimal score,
            String gradeLabel,
            boolean passed,
            String department,
            String category) {}

    public record RawOfferingRow(
            String externalSectionKey,
            String courseCode,
            String courseName,
            String classCode,
            BigDecimal credits,
            String teacher,
            String campus,
            String department,
            String category,
            String rawSchedule,
            int capacity,
            Integer enrolledCount) {}

    public record RawProgramNode(
            String kzh,
            String parentKzh,
            String name,
            double sortOrder,
            BigDecimal minCredits,
            int minCourses,
            int minSubgroups,
            String courseCategory,
            String notes) {}

    public record RawProgramCourse(
            String kzh,
            String courseCode,
            String courseName,
            BigDecimal credits,
            String department,
            String category,
            boolean required) {}

    public record RawProgramScheme(
            String code,
            String name,
            String major,
            Integer gradeYear,
            BigDecimal minCredits,
            String requirementText,
            List<RawProgramNode> nodes,
            List<RawProgramCourse> courses) {
        public RawProgramScheme(
                String code,
                String name,
                String major,
                Integer gradeYear,
                BigDecimal minCredits,
                String requirementText) {
            this(code, name, major, gradeYear, minCredits, requirementText, List.of(), List.of());
        }
    }

    public record AdminProgramSyncRequest(List<Integer> entryYears, String keyword, Boolean fullYear) {}

    public record RawProgramCatalogItem(
            String code,
            String name,
            String major,
            Integer gradeYear,
            String studyType,
            BigDecimal minCredits,
            String requirementText,
            List<RawProgramNode> nodes,
            List<RawProgramCourse> courses) {
        public RawProgramCatalogItem(
                String code,
                String name,
                String major,
                Integer gradeYear,
                String studyType,
                BigDecimal minCredits,
                String requirementText) {
            this(code, name, major, gradeYear, studyType, minCredits, requirementText, List.of(), List.of());
        }
    }

    public record ProgramCatalogBundle(
            OffsetDateTime fetchedAt,
            List<RawProgramCatalogItem> programs,
            List<SourceStatus> sources) {}

    public record NjuBundle(
            OffsetDateTime fetchedAt,
            StudentProfile profile,
            String currentTermCode,
            String catalogTermCode,
            boolean termPublished,
            List<RawTimetableRow> timetable,
            List<RawTranscriptRow> transcript,
            List<RawOfferingRow> offerings,
            RawProgramScheme scheme,
            List<SourceStatus> sources) {}
}
