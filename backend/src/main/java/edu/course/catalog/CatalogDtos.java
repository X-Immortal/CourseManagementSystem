package edu.course.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class CatalogDtos {
    private CatalogDtos() {}

    // ---- Shared Term DTO (exact contract for GET /terms) ----
    public record TermSummary(
            long id,
            String name,
            int weekCount,
            LocalDate startsOn,
            Instant enrollmentOpens,
            Instant enrollmentCloses
    ) {}

    public record AdminTermItem(
            long id,
            String name,
            int weekCount,
            LocalDate startsOn,
            Instant enrollmentOpens,
            Instant enrollmentCloses,
            String roundStatus,
            int sectionCount,
            int publishedCount
    ) {}

    public record TermUpsertRequest(
            @NotBlank(message = "学期名称不能为空") @Size(max = 120) String name,
            @NotNull(message = "教学周数不能为空") @Min(1) @Max(32) Integer weekCount,
            @NotNull(message = "开学日期不能为空") LocalDate startsOn,
            @NotNull(message = "选课开始时间不能为空") Instant enrollmentOpens,
            @NotNull(message = "选课结束时间不能为空") Instant enrollmentCloses
    ) {}

    // ---- Course Directory DTOs ----
    public record CourseItem(
            long id,
            String code,
            String name,
            BigDecimal credits,
            String department,
            String category,
            String description,
            int sectionCount
    ) {}

    public record CourseUpsertRequest(
            @NotBlank(message = "课程号不能为空") @Size(max = 40) String code,
            @NotBlank(message = "课程名称不能为空") @Size(max = 120) String name,
            @NotNull(message = "学分不能为空") @DecimalMin(value = "0.0", message = "学分不能为负数") BigDecimal credits,
            @NotBlank(message = "开课单位不能为空") @Size(max = 80) String department,
            @NotBlank(message = "课程类别不能为空") @Size(max = 60) String category,
            @Size(max = 2000) String description
    ) {}

    // ---- Teacher Reference DTO ----
    public record TeacherOption(
            long id,
            String username,
            String displayName
    ) {}

    // ---- Meeting & Effective Schedule DTOs ----
    public record MeetingDto(
            Long id,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks,
            String room,
            String formatted
    ) {}

    public record MeetingInput(
            @NotNull(message = "星期不能为空") @Min(1) @Max(7) Integer weekday,
            @NotNull(message = "开始节次不能为空") @Min(1) @Max(12) Integer firstPeriod,
            @NotNull(message = "结束节次不能为空") @Min(1) @Max(12) Integer lastPeriod,
            @NotEmpty(message = "上课周次不能为空") List<@NotNull @Min(1) @Max(32) Integer> weeks,
            @NotBlank(message = "上课地点不能为空") @Size(max = 120) String room
    ) {}

    public record EffectiveMeetingSummary(
            long meetingId,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks,
            String room,
            boolean adjusted,
            String formatted
    ) {}

    // ---- Section DTOs (Teacher & Admin) ----
    public record SectionItem(
            long id,
            long courseId,
            String courseCode,
            String courseName,
            BigDecimal credits,
            String department,
            String category,
            String courseDescription,
            long termId,
            String termName,
            long teacherId,
            String teacherUsername,
            String teacherName,
            String classCode,
            String campus,
            int capacity,
            int enrolledCount,
            String requiredMajor,
            Integer requiredYear,
            Instant addDeadline,
            Instant dropDeadline,
            CatalogEnums.TimeKind timeKind,
            CatalogEnums.SectionStatus status,
            String syllabus,
            String assessment,
            boolean assessmentPending,
            String calendar,
            Instant contentUpdatedAt,
            List<MeetingDto> meetings,
            List<EffectiveMeetingSummary> effectiveMeetings
    ) {}

    public record SectionUpsertRequest(
            @NotNull(message = "课程不能为空") Long courseId,
            @NotNull(message = "学期不能为空") Long termId,
            @NotNull(message = "任课教师不能为空") Long teacherId,
            @NotBlank(message = "教学班号不能为空") @Size(max = 30) String classCode,
            @NotBlank(message = "校区不能为空") @Size(max = 40) String campus,
            @NotNull(message = "容量不能为空") @Min(value = 1, message = "容量必须大于 0") Integer capacity,
            @Size(max = 80) String requiredMajor,
            @Min(2000) @Max(2100) Integer requiredYear,
            Instant addDeadline,
            Instant dropDeadline,
            @NotNull(message = "排课类型不能为空") CatalogEnums.TimeKind timeKind,
            @Valid List<MeetingInput> meetings
    ) {}

    // ---- Teacher Content & Roster DTOs ----
    public record TeacherContentUpdateRequest(
            @Size(max = 8000) String syllabus,
            @Size(max = 2000) String assessment,
            @Size(max = 8000) String calendar
    ) {}

    public record RosterStudentItem(
            long studentId,
            String username,
            String displayName,
            String major,
            Integer entryYear,
            CatalogEnums.EnrollmentSource source,
            Instant updatedAt
    ) {}

    public record RosterResponse(
            long sectionId,
            int totalActive,
            int assignedCount,
            int selfCount,
            List<String> availableMajors,
            List<Integer> availableEntryYears,
            List<RosterStudentItem> students
    ) {}

    // ---- Admin Publish Preview & Conflict DTOs ----
    public record ScheduleConflictItem(
            String conflictType,
            long conflictSectionId,
            String courseCode,
            String courseName,
            String classCode,
            String teacherName,
            String campus,
            String room,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> overlapWeeks,
            String summary
    ) {}

    public record StudentViewPreview(
            long sectionId,
            String courseCode,
            String courseName,
            BigDecimal credits,
            String department,
            String category,
            String classCode,
            String teacherName,
            String campus,
            int enrolledCount,
            int capacity,
            int remainingSeats,
            CatalogEnums.TimeKind timeKind,
            String timeKindLabel,
            List<String> meetingSummaries,
            String scheduleNotice,
            String assessmentSummary,
            boolean assessmentPending,
            String eligibilitySummary,
            String windowSummary,
            Instant contentUpdatedAt
    ) {}

    public record PublishPreviewResponse(
            long sectionId,
            CatalogEnums.SectionStatus currentStatus,
            boolean canPublish,
            List<String> blockers,
            List<String> warnings,
            List<ScheduleConflictItem> teacherConflicts,
            List<ScheduleConflictItem> roomConflicts,
            StudentViewPreview studentPreview
    ) {}

    // ---- Admin Impact, Close & Cancel DTOs ----
    public record SectionImpactResponse(
            long sectionId,
            String courseCode,
            String courseName,
            String classCode,
            CatalogEnums.SectionStatus status,
            int enrolledCount,
            int assignedCount,
            int selfCount,
            List<RosterStudentItem> affectedStudents
    ) {}

    public record CloseSectionRequest(
            @Size(max = 500) String reason,
            boolean confirmed
    ) {}

    public record CancelSectionRequest(
            @NotBlank(message = "停开原因不能为空") @Size(max = 500) String reason,
            boolean confirmed
    ) {}

    public record CancelSectionResult(
            SectionItem section,
            int droppedCount,
            List<RosterStudentItem> affectedStudents
    ) {}

    // ---- Audit Activity Log DTO ----
    public record ActivityItem(
            long id,
            long actorId,
            String actorName,
            String actorRole,
            String action,
            Long sectionId,
            String sectionLabel,
            Long subjectId,
            String subjectName,
            String detail,
            Instant occurredAt
    ) {}
}
