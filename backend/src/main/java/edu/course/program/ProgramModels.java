package edu.course.program;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;

public final class ProgramModels {
    private ProgramModels() {}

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
            String notes) {}

    public record PoolCourse(
            long courseId,
            long categoryId,
            String code,
            String name,
            BigDecimal catalogCredits,
            boolean required,
            BigDecimal credits,
            String ruleNote) {}

    public record Plan(Version version, List<Category> categories, List<PoolCourse> pool) {}

    public record Student(long id, String username, String displayName, Long versionId) {}

    public record Course(long id, String code, String name, BigDecimal credits) {}

    public record Options(List<Version> versions, List<Student> students, List<Course> courses) {}

    public record NewVersion(
            @NotBlank @Size(max = 60) String code,
            @NotBlank @Size(max = 120) String name,
            @NotBlank @Size(max = 100) String major,
            @Min(1900) @Max(2200) int entryYear,
            @NotBlank @Size(max = 40) String studyType,
            @NotNull @PositiveOrZero @Digits(integer = 5, fraction = 2) BigDecimal minCredits,
            @NotNull @Size(max = 2000) String notes,
            @NotEmpty @Size(max = 200) List<@NotNull @Valid NewCategory> categories) {}

    public record NewCategory(
            @NotBlank @Size(max = 100) String name,
            @NotNull @PositiveOrZero @Digits(integer = 5, fraction = 2) BigDecimal minCredits,
            @PositiveOrZero int minCourses,
            @NotNull @Size(max = 1200) String notes,
            @NotNull List<@NotNull @Valid NewPoolCourse> courses,
            @NotNull List<@NotNull @Valid NewCategory> children) {}

    public record NewPoolCourse(
            @Positive long courseId,
            boolean required,
            @NotNull @PositiveOrZero @Digits(integer = 3, fraction = 2) BigDecimal credits,
            @NotBlank @Size(max = 600) String ruleNote) {}

    public record Binding(@Positive long versionId) {}

    public record Attribution(
            Long versionId,
            String versionCode,
            Long categoryId,
            String categoryPath,
            BigDecimal credits,
            String ruleNote) {}
}
