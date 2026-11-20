package edu.course.progress;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ProgressDtos {
    private ProgressDtos() {}

    public record TermOption(long id, String name) {}

    public record ProgramOption(
            long id,
            String code,
            String name,
            String major,
            int entryYear,
            String studyType,
            BigDecimal totalCredits,
            String description,
            boolean isBound) {}

    public record CourseOption(
            long id,
            String code,
            String name,
            BigDecimal credits,
            String department,
            String category) {}

    public record StudentOption(
            long id,
            String username,
            String displayName,
            String major,
            Integer entryYear) {}

    public record FlatCategoryOption(
            long id,
            long programId,
            String programName,
            String name,
            String fullPath) {}

    // ---------------- Student DTOs ----------------

    public record StudentInfo(
            long id,
            String username,
            String displayName,
            String major,
            Integer entryYear) {}

    public record ProgressSummary(
            BigDecimal requiredTotalCredits,
            BigDecimal completedCredits,
            int completedCourses,
            BigDecimal inProgressCredits,
            int inProgressCourses,
            BigDecimal remainingCredits,
            BigDecimal pendingRecognitionCredits,
            int pendingRecognitionCourses,
            int failedCourses,
            int pendingConfirmationCourses) {}

    public record MissingRequiredCourse(
            long courseId,
            String courseCode,
            String courseName,
            BigDecimal catalogCredits) {}

    public record CategoryCourseItem(
            long courseId,
            String courseCode,
            String courseName,
            BigDecimal catalogCredits,
            BigDecimal recognizedCredits,
            String recognitionRule,
            boolean isRequired,
            String studentStatus) {}

    public record CategoryProgressNode(
            long id,
            Long parentId,
            String name,
            String fullPath,
            BigDecimal minCredits,
            int minCourses,
            String notes,
            BigDecimal completedCredits,
            int completedCourses,
            BigDecimal inProgressCredits,
            int inProgressCourses,
            BigDecimal remainingCredits,
            int remainingCourses,
            BigDecimal poolCredits,
            int poolCourses,
            List<MissingRequiredCourse> missingRequiredCourses,
            List<CategoryCourseItem> courses,
            List<CategoryProgressNode> children) {}

    public record StudentResultItem(
            long resultId,
            long termId,
            String termName,
            long courseId,
            String courseCode,
            String courseName,
            Long sectionId,
            String classCode,
            String teacherName,
            BigDecimal score,
            String gradeLabel,
            boolean passed,
            BigDecimal catalogCredits,
            BigDecimal recognizedCredits,
            boolean creditDifference,
            Long categoryId,
            String categoryPath,
            String recognitionStatus,
            String recognitionRule,
            String pendingReason,
            String confirmedByName,
            Instant confirmedAt,
            int correctionCount) {}

    public record StudentInProgressItem(
            long enrollmentId,
            long sectionId,
            long termId,
            String termName,
            long courseId,
            String courseCode,
            String courseName,
            BigDecimal catalogCredits,
            String classCode,
            String campus,
            String teacherName,
            String enrollmentSource,
            String resultStatus,
            String categoryPath) {}

    public record StudentProgressOverview(
            StudentInfo student,
            ProgramOption program,
            List<ProgramOption> availablePrograms,
            ProgressSummary summary,
            List<CategoryProgressNode> categories,
            List<StudentResultItem> completedRecords,
            List<StudentInProgressItem> inProgressRecords,
            List<StudentResultItem> failedRecords,
            List<StudentResultItem> pendingRecognitionRecords) {}

    public record CorrectionLogItem(
            long id,
            long resultId,
            BigDecimal prevScore,
            BigDecimal newScore,
            Boolean prevPassed,
            Boolean newPassed,
            BigDecimal prevRecognizedCredits,
            BigDecimal newRecognizedCredits,
            Long prevCategoryId,
            String prevCategoryPath,
            Long newCategoryId,
            String newCategoryPath,
            String prevRecognitionStatus,
            String newRecognitionStatus,
            String prevRecognitionRule,
            String newRecognitionRule,
            String reason,
            long correctedBy,
            String correctedByName,
            Instant correctedAt) {}

    public record ResultTraceDetail(
            StudentResultItem record,
            List<CorrectionLogItem> corrections) {}

    // ---------------- Teacher DTOs ----------------

    public record TeacherSectionSummary(
            long sectionId,
            long termId,
            String termName,
            long courseId,
            String courseCode,
            String courseName,
            BigDecimal catalogCredits,
            String classCode,
            String campus,
            String sectionStatus,
            int enrolledCount,
            int draftCount,
            int submittedCount,
            int confirmedCount,
            int returnedCount) {}

    public record TeacherSectionListResponse(
            List<TermOption> terms,
            List<TeacherSectionSummary> sections) {}

    public record TeacherRosterItem(
            long studentId,
            String studentUsername,
            String studentName,
            String major,
            Integer entryYear,
            String enrollmentSource,
            Long resultId,
            BigDecimal score,
            String gradeLabel,
            Boolean passed,
            String status,
            String teacherNote,
            String reviewNote,
            Instant submittedAt,
            Instant confirmedAt,
            BigDecimal recognizedCredits) {}

    public record TeacherSectionRoster(
            TeacherSectionSummary section,
            List<TeacherRosterItem> roster) {}

    public record TeacherResultEntryInput(
            @NotNull Long studentId,
            @DecimalMin("0") @DecimalMax("100") BigDecimal score,
            @Size(max = 32) String gradeLabel,
            Boolean passed,
            @Size(max = 300) String teacherNote) {}

    public record SaveResultsRequest(
            @NotEmpty @Valid List<TeacherResultEntryInput> items) {}

    public record SubmitResultsRequest(
            List<Long> studentIds) {}

    // ---------------- Admin DTOs ----------------

    public record AdminResultItem(
            long resultId,
            long studentId,
            String studentUsername,
            String studentName,
            String studentMajor,
            Integer studentEntryYear,
            long termId,
            String termName,
            long courseId,
            String courseCode,
            String courseName,
            Long sectionId,
            String classCode,
            String teacherName,
            BigDecimal score,
            String gradeLabel,
            Boolean passed,
            String status,
            BigDecimal catalogCredits,
            BigDecimal recognizedCredits,
            BigDecimal suggestedRecognizedCredits,
            Long categoryId,
            String categoryPath,
            Long suggestedCategoryId,
            String suggestedCategoryPath,
            String recognitionStatus,
            String recognitionRule,
            String suggestedRecognitionRule,
            String pendingReason,
            String teacherNote,
            String reviewNote,
            Instant submittedAt,
            String confirmedByName,
            Instant confirmedAt,
            int correctionCount) {}

    public record AdminResultWorkspace(
            List<TermOption> terms,
            List<StudentOption> students,
            List<CourseOption> courses,
            List<FlatCategoryOption> categories,
            List<AdminResultItem> records) {}

    public record ConfirmResultRequest(
            @NotNull @DecimalMin("0") @DecimalMax("30") BigDecimal recognizedCredits,
            Long categoryId,
            @NotNull RecognitionStatus recognitionStatus,
            @Size(max = 300) String recognitionRule,
            @Size(max = 300) String pendingReason,
            @Size(max = 300) String reviewNote) {}

    public record ReturnResultRequest(
            @NotBlank @Size(max = 300) String reviewNote) {}

    public record CorrectResultRequest(
            @DecimalMin("0") @DecimalMax("100") BigDecimal score,
            @NotBlank @Size(max = 32) String gradeLabel,
            @NotNull Boolean passed,
            @NotNull @DecimalMin("0") @DecimalMax("30") BigDecimal recognizedCredits,
            Long categoryId,
            @NotNull RecognitionStatus recognitionStatus,
            @Size(max = 300) String recognitionRule,
            @Size(max = 300) String pendingReason,
            @NotBlank @Size(max = 300) String reason) {}

    public record DirectResultRequest(
            @NotNull Long studentId,
            @NotNull Long termId,
            @NotNull Long courseId,
            @DecimalMin("0") @DecimalMax("100") BigDecimal score,
            @NotBlank @Size(max = 32) String gradeLabel,
            @NotNull Boolean passed,
            @NotNull @DecimalMin("0") @DecimalMax("30") BigDecimal recognizedCredits,
            Long categoryId,
            @NotNull RecognitionStatus recognitionStatus,
            @Size(max = 300) String recognitionRule,
            @Size(max = 300) String pendingReason,
            @Size(max = 300) String reviewNote) {}

    public record AdminCategoryCourseItem(
            long id,
            long categoryId,
            long courseId,
            String courseCode,
            String courseName,
            BigDecimal catalogCredits,
            String department,
            boolean isRequired,
            BigDecimal recognizedCredits,
            String recognitionRule) {}

    public record AdminCategoryNode(
            long id,
            long programId,
            Long parentId,
            String name,
            String fullPath,
            BigDecimal minCredits,
            int minCourses,
            int sortOrder,
            String notes,
            BigDecimal poolCredits,
            int poolCourses,
            List<AdminCategoryCourseItem> courses,
            List<AdminCategoryNode> children) {}

    public record AdminProgramWorkspace(
            List<ProgramOption> programs,
            ProgramOption selectedProgram,
            List<AdminCategoryNode> categories,
            List<CourseOption> allCourses) {}

    public record ProgramInput(@NotBlank @Size(max=60) String code, @NotBlank @Size(max=120) String name,
            @NotBlank @Size(max=100) String major, @Min(2000) @jakarta.validation.constraints.Max(2200) int entryYear,
            @NotBlank @Size(max=30) String studyType, @NotNull @DecimalMin("0") @DecimalMax("1000") BigDecimal totalCredits,
            @Size(max=1000) String description) {}

    public record UpdateCategoryRequest(
            @NotBlank @Size(max = 100) String name,
            @NotNull @DecimalMin("0") @DecimalMax("300") BigDecimal minCredits,
            @NotNull @Min(0) Integer minCourses,
            @Size(max = 500) String notes) {}

    public record CreateCategoryRequest(
            Long parentId,
            @NotBlank @Size(max = 100) String name,
            @NotNull @DecimalMin("0") @DecimalMax("300") BigDecimal minCredits,
            @NotNull @Min(0) Integer minCourses,
            @NotNull @Min(0) Integer sortOrder,
            @Size(max = 500) String notes) {}

    public record UpsertCategoryCourseRequest(
            @NotNull Long courseId,
            @NotNull Boolean isRequired,
            @DecimalMin("0") @DecimalMax("30") BigDecimal recognizedCredits,
            @Size(max = 300) String recognitionRule) {}
}
