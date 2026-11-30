package edu.course.progress;

import edu.course.program.ProgramModels.PoolCourse;
import edu.course.program.ProgramModels.Version;
import edu.course.results.ResultModels.Recognition;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class ProgressModels {
    private ProgressModels() {}

    public record Confirmed(
            long id,
            long courseId,
            String courseCode,
            String courseName,
            String termName,
            String classCode,
            BigDecimal score,
            String gradeLabel,
            boolean passed,
            BigDecimal catalogCredits,
            BigDecimal recognizedCredits,
            String versionCode,
            Long categoryId,
            String categoryPath,
            String ruleNote,
            String pendingReason,
            String confirmedName,
            OffsetDateTime confirmedAt,
            Recognition recognition) {}

    public record Studying(
            long sectionId,
            long courseId,
            String code,
            String name,
            String classCode,
            BigDecimal credits,
            boolean pendingConfirmation) {}

    public record Counts(
            BigDecimal completedCredits,
            int completedCourses,
            BigDecimal studyingCredits,
            int studyingCourses,
            BigDecimal remainingCredits,
            int remainingCourses) {}

    public record CategoryProgress(
            long id,
            Long parentId,
            String name,
            String path,
            int depth,
            BigDecimal minCredits,
            int minCourses,
            String notes,
            BigDecimal poolCredits,
            int poolCourses,
            Counts counts,
            List<PoolCourse> courses,
            List<PoolCourse> missingRequired) {}

    public record Overview(
            Version version,
            Counts counts,
            List<CategoryProgress> categories,
            List<Confirmed> confirmed,
            List<Studying> studying,
            int pendingRecognition,
            int pendingConfirmation) {}
}
