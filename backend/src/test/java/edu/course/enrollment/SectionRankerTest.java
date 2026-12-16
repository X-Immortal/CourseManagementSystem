package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;
import static org.junit.jupiter.api.Assertions.*;

import edu.course.academic.EnrollmentSource;
import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;
import edu.course.program.ProgramModels.Attribution;
import edu.course.progress.ProgressModels;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

class SectionRankerTest {
    private static final Student SE_STUDENT = new Student("软件工程", 2024);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T08:00:00Z");

    @Test
    void priorPassedCourseDropsToTier3BelowDirectlyEnrollableCourses() {
        var passedHistory =
                candidate(
                        section(1, 101, "00000041", "中国近现代史纲要", "01", "鼓楼", 100, 20, null),
                        List.of(),
                        List.of(),
                        List.of(new PriorStudy(1, "2025—2026 第一学期", true)),
                        List.of());
        var openElective =
                candidate(
                        section(2, 102, "25000900", "软件架构设计", "01", "鼓楼", 60, 20, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        var ctx = new SectionRanker.Context(SE_STUDENT, "鼓楼", Set.of(), Map.of(), Map.of(), Set.of());

        var ranked =
                SectionRanker.rank(
                        List.of(passedHistory, openElective), SortMode.RECOMMENDED, ctx);

        assertEquals("25000900", ranked.getFirst().section().code());
        assertEquals(3, SectionRanker.evaluate(passedHistory, ctx).tier());
        assertEquals(0, SectionRanker.evaluate(openElective, ctx).tier());
    }

    @Test
    void ordersRequiredGapAboveOpenGraduationAboveAdvisoryAboveUnmatched() {
        var gradCore = openCategory(10, null, "专业核心", "ALL", "GRADUATION", 6, 0, 0);
        var gradElec = openCategory(11, null, "专业选修", "ALL", "GRADUATION", 4, 0, 0);
        var advisory = openCategory(12, null, "保研建议", "ALL", "ADVISORY", 4, 0, 0);

        var ctx =
                new SectionRanker.Context(
                        SE_STUDENT,
                        "鼓楼",
                        Set.of(101L),
                        Map.of(10L, gradCore, 11L, gradElec),
                        Map.of(12L, advisory),
                        Set.of());

        var cUnmatched =
                candidate(
                        section(4, 104, "0001", "无归属课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        var cAdvisory =
                candidate(
                        section(3, 103, "0002", "保研建议课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(attr(12, "保研建议", 2, true)));
        var cGradElec =
                candidate(
                        section(2, 102, "0003", "专业选修课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(attr(11, "专业选修", 2, true)));
        var cRequired =
                candidate(
                        section(1, 101, "0004", "专业必选课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(attr(10, "专业核心", 3, true)));

        var ranked =
                SectionRanker.rank(
                        List.of(cUnmatched, cAdvisory, cGradElec, cRequired),
                        SortMode.RECOMMENDED,
                        ctx);

        assertEquals(
                List.of("0004", "0003", "0002", "0001"),
                ranked.stream().map(c -> c.section().code()).toList());
    }

    @Test
    void favorsActiveChooseKBranchAndIgnoresAlternativeNotNeeded() {
        var parent = openCategory(100, null, "方向选修", "CHOOSE_K", "GRADUATION", 6, 2, 0);
        var branchA = openCategory(101, 100L, "方向 A", "ALL", "GRADUATION", 4, 2, 0);
        var branchB = openCategory(102, 100L, "方向 B", "ALL", "GRADUATION", 4, 0, 0);
        var altNotNeeded =
                new ProgressModels.CategoryProgress(
                        103,
                        100L,
                        "方向 C",
                        "方向选修 / 方向 C",
                        1,
                        BigDecimal.valueOf(4),
                        0,
                        "",
                        "ALL",
                        0,
                        "GRADUATION",
                        BigDecimal.valueOf(8),
                        4,
                        new ProgressModels.Counts(
                                BigDecimal.ZERO,
                                0,
                                BigDecimal.ZERO,
                                0,
                                BigDecimal.ZERO,
                                0),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        ProgressModels.NodeStatus.ALTERNATIVE_NOT_NEEDED,
                        "方向 A");

        var overview =
                new ProgressModels.Overview(
                        null,
                        null,
                        List.of(parent, branchA, branchB, altNotNeeded),
                        List.of(),
                        List.of(),
                        0,
                        0);
        var ctx = SectionRanker.Context.build(SE_STUDENT, List.of(), overview);

        var cA =
                candidate(
                        section(1, 201, "2502", "方向A课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(attr(101, "方向选修 / 方向 A", 2, true)));
        var cB =
                candidate(
                        section(2, 202, "2501", "方向B课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(attr(102, "方向选修 / 方向 B", 2, true)));
        var cC =
                candidate(
                        section(3, 203, "2500", "方向C替代课", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(attr(103, "方向选修 / 方向 C", 2, true)));

        var ranked = SectionRanker.rank(List.of(cC, cB, cA), SortMode.RECOMMENDED, ctx);
        assertEquals(
                List.of("2502", "2501", "2500"),
                ranked.stream().map(c -> c.section().code()).toList());
        assertEquals(0, SectionRanker.evaluate(cC, ctx).curriculumScore());
    }

    @Test
    void penalizesExtraSectionsOfSameCourseAndCampusTransfer() {
        var ctx = new SectionRanker.Context(SE_STUDENT, "鼓楼", Set.of(), Map.of(), Map.of(), Set.of());

        var course1Sec1 =
                candidate(
                        section(1, 301, "2501", "课程一", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        var course1Sec2 =
                candidate(
                        section(2, 301, "2501", "课程一", "02", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        var course2Sec1 =
                candidate(
                        section(3, 302, "2502", "课程二", "01", "鼓楼", 60, 10, null),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        var course3Transfer =
                candidate(
                        section(4, 303, "2500", "跨校区课", "01", "仙林", 60, 10, null),
                        List.of(),
                        List.of(
                                new ScheduleAlert(
                                        ScheduleKind.CAMPUS_TRANSFER,
                                        99,
                                        "已选课",
                                        "01",
                                        EnrollmentSource.SELF,
                                        "鼓楼",
                                        1,
                                        1,
                                        2,
                                        List.of(1))),
                        List.of(),
                        List.of());

        var ranked =
                SectionRanker.rank(
                        List.of(course3Transfer, course1Sec2, course2Sec1, course1Sec1),
                        SortMode.RECOMMENDED,
                        ctx);

        // First two items should be distinct courses (2501-01, 2502-01), then 2501-02 folded after
        assertEquals(
                List.of("2501:01", "2502:01", "2501:02", "2500:01"),
                ranked.stream()
                        .map(c -> c.section().code() + ":" + c.section().classCode())
                        .toList());
    }

    @Test
    void supportsExplicitCodeSeatsAndCreditsSortModes() {
        var ctx = new SectionRanker.Context(SE_STUDENT, null, Set.of(), Map.of(), Map.of(), Set.of());
        var a =
                candidate(
                        sectionWithCredits(1, 1, "B001", "课B", "01", 50, 45, 4),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());
        var b =
                candidate(
                        sectionWithCredits(2, 2, "A001", "课A", "01", 100, 10, 2),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of());

        assertEquals(
                List.of("A001", "B001"),
                SectionRanker.rank(List.of(a, b), SortMode.CODE, ctx).stream()
                        .map(c -> c.section().code())
                        .toList());
        assertEquals(
                List.of("A001", "B001"),
                SectionRanker.rank(List.of(a, b), SortMode.SEATS, ctx).stream()
                        .map(c -> c.section().code())
                        .toList());
        assertEquals(
                List.of("B001", "A001"),
                SectionRanker.rank(List.of(a, b), SortMode.CREDITS, ctx).stream()
                        .map(c -> c.section().code())
                        .toList());
    }

    private static ProgressModels.CategoryProgress openCategory(
            long id,
            Long parentId,
            String name,
            String choiceMode,
            String level,
            int remainingCredits,
            int completedCredits,
            int studyingCredits) {
        return new ProgressModels.CategoryProgress(
                id,
                parentId,
                name,
                name,
                parentId == null ? 0 : 1,
                BigDecimal.valueOf(remainingCredits + completedCredits),
                0,
                "",
                choiceMode,
                "CHOOSE_K".equals(choiceMode) ? 1 : 0,
                level,
                BigDecimal.valueOf(12),
                6,
                new ProgressModels.Counts(
                        BigDecimal.valueOf(completedCredits),
                        completedCredits > 0 ? 1 : 0,
                        BigDecimal.valueOf(studyingCredits),
                        studyingCredits > 0 ? 1 : 0,
                        BigDecimal.valueOf(remainingCredits),
                        0),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                ProgressModels.NodeStatus.IN_PROGRESS,
                null);
    }

    private static Section section(
            long id,
            long courseId,
            String code,
            String name,
            String classCode,
            String campus,
            int capacity,
            int occupied,
            EnrollmentSource source) {
        return new Section(
                id,
                1,
                courseId,
                code,
                name,
                BigDecimal.valueOf(2),
                "软件学院",
                "核心",
                "",
                "教师",
                classCode,
                campus,
                capacity,
                occupied,
                null,
                null,
                NOW.minusDays(1),
                NOW.plusDays(1),
                null,
                null,
                TimeKind.FIXED,
                SectionStatus.PUBLISHED,
                source,
                "",
                "闭卷考试",
                "",
                null);
    }

    private static Section sectionWithCredits(
            long id,
            long courseId,
            String code,
            String name,
            String classCode,
            int capacity,
            int occupied,
            int credits) {
        return new Section(
                id,
                1,
                courseId,
                code,
                name,
                BigDecimal.valueOf(credits),
                "软件学院",
                "核心",
                "",
                "教师",
                classCode,
                "鼓楼",
                capacity,
                occupied,
                null,
                null,
                NOW.minusDays(1),
                NOW.plusDays(1),
                null,
                null,
                TimeKind.FIXED,
                SectionStatus.PUBLISHED,
                null,
                "",
                "闭卷考试",
                "",
                null);
    }

    private static SectionRanker.Candidate candidate(
            Section s,
            List<Reason> addBlocks,
            List<ScheduleAlert> alerts,
            List<PriorStudy> prior,
            List<Attribution> attrs) {
        return new SectionRanker.Candidate(
                s, new Check(addBlocks, List.of(), List.of(), alerts), prior, attrs);
    }

    private static Attribution attr(
            long catId, String path, int credits, boolean countsTowardTotal) {
        return new Attribution(
                catId,
                path,
                "POOL",
                BigDecimal.valueOf(credits),
                countsTowardTotal,
                "",
                BigDecimal.valueOf(credits));
    }
}
