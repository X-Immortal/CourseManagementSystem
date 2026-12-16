package edu.course.enrollment;

import edu.course.academic.EnrollmentSource;
import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;
import edu.course.program.ProgramModels.Attribution;
import edu.course.shared.AuditAction;

import io.swagger.v3.oas.annotations.Parameter;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class EnrollmentRecords {
    private EnrollmentRecords() {}

    enum SectionTab {
        MAJOR,
        PUBLIC,
        GENERAL_REQUIRED,
        PE,
        YUEDU,
        CROSS_MAJOR;

        static SectionTab parse(String value) {
            if (value == null || value.isBlank()) return null;
            try {
                return SectionTab.valueOf(value.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    enum SectionSubTab {
        GENERAL_EDU,
        SCIENCE_LIGHT,
        PUBLIC_ELECTIVE,
        MATH,
        ENGLISH,
        POLITICS_MILITARY,
        COMPUTER;

        static SectionSubTab parse(String value) {
            if (value == null || value.isBlank()) return null;
            try {
                return SectionSubTab.valueOf(value.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    enum SortMode {
        RECOMMENDED,
        CODE,
        SEATS,
        CREDITS;

        static SortMode parse(String value) {
            if (value == null || value.isBlank()) return RECOMMENDED;
            try {
                return SortMode.valueOf(value.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return RECOMMENDED;
            }
        }
    }

    record Search(
            @Positive long termId,
            String keyword,
            String code,
            String name,
            String teacher,
            String campus,
            String department,
            String category,
            @Positive Long categoryId,
            @Positive Long courseId,
            @Min(1) @Max(32) Integer week,
            @Min(1) @Max(7) Integer weekday,
            @Min(1) @Max(12) Integer period,
            @Min(1) @Max(12) Integer firstPeriod,
            @Min(1) @Max(12) Integer lastPeriod,
            Boolean hideFull,
            Boolean hideConflict,
            @Min(1) Integer page,
            @Min(1) @Max(100) Integer size,
            String tab,
            String subTab,
            String sort) {
        int pageNumber() {
            return page == null ? 1 : page;
        }

        int pageSize() {
            return size == null ? 10 : size;
        }

        SectionTab parsedTab() {
            return SectionTab.parse(tab);
        }

        SectionSubTab parsedSubTab() {
            return SectionSubTab.parse(subTab);
        }

        SortMode parsedSort() {
            return SortMode.parse(sort);
        }

        @Parameter(hidden = true)
        @AssertTrue(message = "结束节次不能小于开始节次")
        public boolean isPeriodRangeValid() {
            return firstPeriod == null || lastPeriod == null || lastPeriod >= firstPeriod;
        }
    }

    record Section(
            long id,
            long termId,
            long courseId,
            String code,
            String name,
            BigDecimal credits,
            String department,
            String category,
            String description,
            String teacher,
            String classCode,
            String campus,
            int capacity,
            int occupied,
            String requiredMajor,
            Integer requiredYear,
            OffsetDateTime opens,
            OffsetDateTime closes,
            OffsetDateTime addDeadline,
            OffsetDateTime dropDeadline,
            TimeKind timeKind,
            SectionStatus status,
            EnrollmentSource source,
            String syllabus,
            String assessment,
            String calendar,
            OffsetDateTime contentUpdatedAt) {}

    record Meeting(
            long meetingId,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks,
            String room,
            Long changeId) {}

    enum ScheduleKind {
        CONFLICT,
        CAMPUS_TRANSFER
    }

    record ScheduleAlert(
            ScheduleKind kind,
            long sectionId,
            String name,
            String classCode,
            EnrollmentSource source,
            String campus,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            List<Integer> weeks) {}

    enum ReasonKind {
        NOT_OPEN,
        WINDOW_NOT_STARTED,
        WINDOW_ENDED,
        ADD_DEADLINE,
        DROP_DEADLINE,
        MAJOR,
        ENTRY_YEAR,
        SAME_COURSE,
        FULL,
        CONFLICT,
        ASSIGNED,
        REQUIRED,
        UNKNOWN_TIME,
        PRIOR_PASSED
    }

    record Reason(ReasonKind kind, String message) {}

    record PriorStudy(long termId, String termName, boolean passed) {}

    record Check(
            List<Reason> addBlocks,
            List<Reason> dropBlocks,
            List<Reason> warnings,
            List<ScheduleAlert> schedule) {}

    record Entry(
            Section section,
            List<Meeting> meetings,
            Check check,
            List<PriorStudy> priorStudies,
            List<Attribution> attributions) {}

    record FilterOptions(
            List<String> campuses, List<String> departments, List<String> categories) {}

    record Page(
            List<Entry> items,
            long total,
            Map<String, Integer> tabCounts,
            Map<String, Integer> subTabCounts,
            String resolvedTab,
            String resolvedSubTab) {}

    record Student(String major, Integer entryYear) {}

    record Reference(long id, long courseId, String name, String classCode, TimeKind timeKind) {}

    record Category(long id, String name) {}

    record Receipt(long sectionId, boolean active, EnrollmentSource source) {}

    record Event(
            long id,
            AuditAction action,
            String name,
            String code,
            String classCode,
            String detail,
            OffsetDateTime occurredAt) {}

    enum RecommendationGroup {
        REQUIRED_GAP,
        SUGGESTED,
        ELECTIVE
    }

    record RecommendationItem(
            Entry entry,
            RecommendationGroup group,
            String groupLabel,
            String reason,
            List<String> matchedGapPaths) {}

    record UnavailableGap(
            long courseId,
            String code,
            String name,
            String categoryPath,
            String reason) {}

    record GapShortcut(
            String tab,
            String subTab,
            Long categoryId,
            String label,
            String detail,
            int availableCount,
            int missingRequiredCount,
            BigDecimal remainingCredits) {}

    record RecommendationResponse(
            List<GapShortcut> gapShortcuts,
            List<RecommendationItem> items,
            List<UnavailableGap> unavailableGaps) {}
}
