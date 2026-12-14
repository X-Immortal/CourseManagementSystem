package edu.course.results;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class ResultModels {
    private ResultModels() {}

    public enum Status {
        DRAFT,
        SUBMITTED,
        RETURNED,
        CONFIRMED
    }

    public record Grade(
            @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal score,
            @Size(max = 40) String gradeLabel,
            @NotNull Boolean passed) {
        public Grade {
            gradeLabel = gradeLabel == null || gradeLabel.isBlank() ? null : gradeLabel.strip();
        }

        @AssertTrue(message = "请填写分数或等级")
        public boolean isProvided() {
            return score != null || (gradeLabel != null && !gradeLabel.isBlank());
        }
    }

    public record Decision(
            Long manualCategoryId,
            @PositiveOrZero @Digits(integer = 3, fraction = 2) BigDecimal manualCredits,
            @Size(max = 600) String manualRuleNote,
            @Size(max = 600) String pendingReason) {
        @AssertTrue(message = "人工认定必须填写规则依据")
        public boolean isManualNoteValid() {
            return (manualCategoryId == null && manualCredits == null)
                    || (manualRuleNote != null && !manualRuleNote.isBlank());
        }

        @AssertTrue(message = "人工认定学分必须指定要求节点")
        public boolean isManualCategoryValid() {
            return manualCredits == null || manualCategoryId != null;
        }
    }

    public record Register(
            @Positive long studentId,
            @Positive long termId,
            @Positive long courseId,
            @NotNull @Valid Grade grade,
            @Valid Decision decision) {}

    public record Review(@Valid Decision decision) {}

    public record Reason(@NotBlank @Size(max = 600) String reason) {}

    public record Correction(
            @NotNull @Valid Grade grade,
            @Valid Decision decision,
            @NotBlank @Size(max = 600) String reason) {}

    public record Section(long id, String code, String name, String classCode) {}

    public record Roster(
            long studentId,
            String username,
            String studentName,
            Long resultId,
            Status status,
            BigDecimal score,
            String gradeLabel,
            Boolean passed,
            String reviewNote) {}

    public record Entry(
            long id,
            long studentId,
            String studentName,
            long courseId,
            String courseCode,
            String courseName,
            Long sectionId,
            String classCode,
            Status status,
            BigDecimal score,
            String gradeLabel,
            boolean passed,
            String reviewNote,
            String versionCode,
            String categoryPath,
            BigDecimal recognizedCredits,
            String ruleNote,
            String pendingReason,
            String confirmedName,
            OffsetDateTime confirmedAt) {}

    record Key(
            long id, long studentId, long termId, long courseId, Long sectionId, Status status) {}

    public record Change(
            long id,
            long resultId,
            BigDecimal beforeScore,
            String beforeGrade,
            boolean beforePassed,
            BigDecimal beforeCredits,
            String beforeVersion,
            String beforeCategory,
            String beforeRule,
            String beforePending,
            BigDecimal afterScore,
            String afterGrade,
            boolean afterPassed,
            BigDecimal afterCredits,
            String afterVersion,
            String afterCategory,
            String afterRule,
            String afterPending,
            String reason,
            String correctedName,
            OffsetDateTime correctedAt) {}
}
