package edu.course.progress;

import edu.course.program.ProgramModels.Version;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class ProgressModels {
    private ProgressModels() {}

    public enum ContributionStatus {
        COUNTED,
        REPEAT,
        CAP_REACHED,
        CONDITION_ONLY,
        UNMATCHED_RULE,
        FAILED
    }

    public enum NodeStatus {
        SATISFIED,
        IN_PROGRESS,
        ALTERNATIVE_NOT_NEEDED
    }

    public enum OfferingStatus {
        OFFERED_CURRENT_TERM,
        OFFERED_HISTORICALLY,
        NO_OFFERING_DATA
    }

    public record Snapshot(
            long id,
            Long versionId,
            String versionCode,
            Long categoryId,
            String categoryPath,
            String matchSource,
            BigDecimal recognizedCredits,
            boolean countsTowardTotal,
            String ruleNote) {}

    public record MatchedCategory(
            long categoryId,
            String categoryPath,
            String matchSource,
            BigDecimal recognizedCredits,
            boolean countsTowardTotal,
            boolean capped,
            String ruleNote) {}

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
            BigDecimal totalCreditContribution,
            ContributionStatus contributionStatus,
            List<MatchedCategory> matchedCategories,
            List<Snapshot> snapshots,
            String versionCode,
            Long categoryId,
            String categoryPath,
            String ruleNote,
            String pendingReason,
            String confirmedName,
            OffsetDateTime confirmedAt) {}

    public record Studying(
            long sectionId,
            long courseId,
            String code,
            String name,
            String classCode,
            BigDecimal credits,
            boolean pendingConfirmation,
            String source) {}

    public record Counts(
            BigDecimal completedCredits,
            int completedCourses,
            BigDecimal studyingCredits,
            int studyingCourses,
            BigDecimal remainingCredits,
            int remainingCourses) {}

    public record CourseLine(
            long courseId,
            String code,
            String name,
            boolean required,
            BigDecimal catalogCredits,
            BigDecimal recognizedCredits,
            String status,
            String ruleNote,
            OfferingStatus offeringStatus,
            String offeringTermName,
            Integer currentSections,
            Long sectionId,
            String classCode,
            String source) {}

    public record CategoryProgress(
            long id,
            Long parentId,
            String name,
            String path,
            int depth,
            BigDecimal minCredits,
            int minCourses,
            String notes,
            String choiceMode,
            int minSubgroups,
            String requirementLevel,
            BigDecimal poolCredits,
            int poolCourses,
            Counts counts,
            List<CourseLine> courses,
            List<CourseLine> missingRequired,
            List<CourseLine> studyingRequired,
            List<CourseLine> actionableMissing,
            NodeStatus status,
            String satisfiedBy) {}

    public record GapCategory(long id, String name) {}

    public record Overview(
            Version version,
            Counts counts,
            List<CategoryProgress> categories,
            List<Confirmed> confirmed,
            List<Studying> studying,
            int pendingRecognition,
            int pendingConfirmation) {}

    public record SearchContext(
            Overview overview,
            java.util.Map<Long, List<edu.course.program.ProgramModels.Attribution>> attributions) {}
}
