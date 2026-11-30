package edu.course.catalog;

import edu.course.academic.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;

final class CatalogModels {
    private CatalogModels() {}

    record TermForm(
            @NotBlank String name,
            @Min(1) @Max(32) int weekCount,
            @NotNull LocalDate startsOn,
            @NotNull Instant enrollmentOpens,
            @NotNull Instant enrollmentCloses) {}

    record CourseForm(
            @NotBlank String code,
            @NotBlank String name,
            @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 2) BigDecimal credits,
            @NotBlank String department,
            @NotBlank String category,
            @NotNull String description) {}

    record Teacher(long id, String name) {}

    record MeetingForm(
            @Min(1) @Max(7) int weekday,
            @Min(1) @Max(12) int firstPeriod,
            @Min(1) @Max(12) int lastPeriod,
            @NotEmpty List<@NotNull @Min(1) @Max(32) Integer> weeks,
            @NotBlank String room) {}

    record Meeting(
            long id, int weekday, int firstPeriod, int lastPeriod, Integer[] weeks, String room) {}

    record Rules(
            @Positive int capacity,
            String requiredMajor,
            @Min(1900) @Max(2200) Integer requiredYear,
            Instant addDeadline,
            Instant dropDeadline) {}

    record SectionForm(
            @Positive long courseId,
            @Positive long termId,
            @Positive long teacherId,
            @NotBlank String classCode,
            @NotBlank String campus,
            @NotNull TimeKind timeKind,
            @NotNull @Valid Rules rules,
            @NotNull List<@NotNull @Valid MeetingForm> meetings) {}

    record Section(
            long id,
            long courseId,
            String code,
            String name,
            BigDecimal credits,
            String department,
            String category,
            String description,
            long termId,
            String termName,
            long teacherId,
            String teacher,
            String classCode,
            String campus,
            int capacity,
            int enrolled,
            String requiredMajor,
            Integer requiredYear,
            Instant addDeadline,
            Instant dropDeadline,
            TimeKind timeKind,
            SectionStatus status,
            String syllabus,
            String assessment,
            String calendar,
            Instant contentUpdatedAt) {}

    record SectionDetails(Section section, List<Meeting> meetings, List<Meeting> effective) {}

    record Conflict(
            String name,
            String classCode,
            int week,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            String room,
            boolean teacherConflict,
            boolean roomConflict) {}

    record Preview(SectionDetails details, Term term, List<Conflict> conflicts) {}

    record Content(
            @NotNull String syllabus, @NotNull String assessment, @NotNull String calendar) {}

    record Student(
            long id,
            String username,
            String name,
            String major,
            Integer entryYear,
            EnrollmentSource source) {}

    record Cancellation(@NotBlank String reason) {}
}
