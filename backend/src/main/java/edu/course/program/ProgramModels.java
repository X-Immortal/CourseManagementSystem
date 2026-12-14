package edu.course.program;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public final class ProgramModels {
    private ProgramModels() {}

    public enum ChoiceMode {
        ALL,
        CHOOSE_K
    }

    public enum RequirementLevel {
        GRADUATION,
        ADVISORY
    }

    public record Version(
            long id,
            String code,
            String name,
            String major,
            int entryYear,
            String studyType,
            BigDecimal minCredits,
            String notes) {}

    public record Category(
            long id,
            Long parentId,
            String name,
            String path,
            int depth,
            BigDecimal minCredits,
            int minCourses,
            String notes,
            ChoiceMode choiceMode,
            int minSubgroups,
            RequirementLevel requirementLevel) {}

    public record PoolCourse(
            long courseId,
            long categoryId,
            String code,
            String name,
            BigDecimal catalogCredits,
            boolean required,
            BigDecimal creditOverride,
            boolean countsTowardTotal,
            String ruleNote) {
        public BigDecimal recognizedCredits() {
            return creditOverride != null ? creditOverride : catalogCredits;
        }
    }

    public record MatchRule(
            long id,
            long versionId,
            long categoryId,
            Long courseGroupId,
            String department,
            String courseCategory,
            String excludeDepartment,
            BigDecimal creditOverride,
            Integer maxCourses,
            BigDecimal maxCredits,
            boolean countsTowardTotal,
            String ruleNote) {}

    public record GroupCourse(long courseId, String code, String name, BigDecimal credits) {}

    public record CourseGroup(
            long id,
            String code,
            String name,
            String description,
            List<GroupCourse> members) {}

    public record Plan(
            Version version,
            List<Category> categories,
            List<PoolCourse> pool,
            List<MatchRule> rules,
            List<CourseGroup> groups) {}

    public record Student(long id, String username, String displayName, Long versionId) {}

    public record Course(long id, String code, String name, BigDecimal credits) {}

    public record CategoryOption(long id, long versionId, String name, String path) {}

    public record Options(
            List<Version> versions,
            List<Student> students,
            List<Course> courses,
            List<CategoryOption> categories) {}

    public record NewVersion(
            @NotBlank @Size(max = 60) String code,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 100) String major,
            @Min(1900) @Max(2200) int entryYear,
            @NotBlank @Size(max = 40) String studyType,
            @NotNull @PositiveOrZero @Digits(integer = 5, fraction = 2) BigDecimal minCredits,
            @NotNull @Size(max = 4000) String notes,
            @NotEmpty @Size(max = 300) List<@NotNull @Valid NewCategory> categories) {}

    public record NewCategory(
            @NotBlank @Size(max = 120) String name,
            @NotNull @PositiveOrZero @Digits(integer = 5, fraction = 2) BigDecimal minCredits,
            @PositiveOrZero int minCourses,
            @NotNull @Size(max = 2500) String notes,
            ChoiceMode choiceMode,
            @PositiveOrZero Integer minSubgroups,
            RequirementLevel requirementLevel,
            @NotNull List<@NotNull @Valid NewPoolCourse> courses,
            @NotNull List<@NotNull @Valid NewRule> rules,
            @NotNull List<@NotNull @Valid NewCategory> children) {}

    public record NewPoolCourse(
            @Positive long courseId,
            boolean required,
            @PositiveOrZero @Digits(integer = 3, fraction = 2) BigDecimal creditOverride,
            Boolean countsTowardTotal,
            @Size(max = 600) String ruleNote) {}

    public record NewRule(
            @Positive Long courseGroupId,
            @Size(max = 120) String department,
            @Size(max = 120) String courseCategory,
            @Size(max = 120) String excludeDepartment,
            @PositiveOrZero @Digits(integer = 3, fraction = 2) BigDecimal creditOverride,
            @Positive Integer maxCourses,
            @PositiveOrZero @Digits(integer = 5, fraction = 2) BigDecimal maxCredits,
            Boolean countsTowardTotal,
            @Size(max = 600) String ruleNote) {}

    public record NewCourseGroup(
            @NotBlank @Size(max = 80) String code,
            @NotBlank @Size(max = 120) String name,
            @NotNull @Size(max = 1000) String description,
            @NotNull @Size(max = 2000) List<@Positive Long> courseIds) {}

    public record Binding(@Positive long versionId) {}

    public record Attribution(
            long categoryId,
            String categoryPath,
            String matchSource,
            BigDecimal recognizedCredits,
            boolean countsTowardTotal,
            String ruleNote,
            BigDecimal catalogCredits) {}
}
