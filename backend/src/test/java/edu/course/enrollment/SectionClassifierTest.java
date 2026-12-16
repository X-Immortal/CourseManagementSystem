package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;
import static org.junit.jupiter.api.Assertions.*;

import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;
import edu.course.program.ProgramModels.Attribution;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

class SectionClassifierTest {
    private static final Student SE_STUDENT = new Student("软件工程", 2024);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T08:00:00Z");

    @Test
    void classifiesPeAndYueduWithHighestPriority() {
        var pe = section(1, "00000101", "篮球专项", "体育部", "公共课程", null);
        var peCls = SectionClassifier.classify(pe, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.PE, peCls.primaryTab());
        assertEquals(Set.of(SectionTab.PE), peCls.tabs());

        var yuedu = section(2, "00200100", "《论语》经典导读", "文学院", "通识", null);
        var yueduAttr = List.of(attr(10, "通修与通识 / 悦读经典计划 / 经典导读"));
        var yueduCls = SectionClassifier.classify(yuedu, SE_STUDENT, yueduAttr, false);
        assertEquals(SectionTab.YUEDU, yueduCls.primaryTab());
    }

    @Test
    void classifiesGeneralRequiredSubTabsAlignedWithXknju() {
        var history = section(1, "00000041", "中国近现代史纲要", "马克思主义学院", "通修", null);
        var historyCls = SectionClassifier.classify(history, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.GENERAL_REQUIRED, historyCls.primaryTab());
        assertEquals(SectionSubTab.POLITICS_MILITARY, historyCls.generalRequiredSubTab());

        var calculus = section(2, "00100101", "微积分（一）", "数学学院", "通修", null);
        var calculusCls = SectionClassifier.classify(calculus, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.GENERAL_REQUIRED, calculusCls.primaryTab());
        assertEquals(SectionSubTab.MATH, calculusCls.generalRequiredSubTab());

        var english = section(3, "00000201", "大学英语（三）", "大学外语部", "通修", null);
        var englishCls = SectionClassifier.classify(english, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.GENERAL_REQUIRED, englishCls.primaryTab());
        assertEquals(SectionSubTab.ENGLISH, englishCls.generalRequiredSubTab());

        var computer = section(4, "00100301", "大学计算机基础", "计算机学院", "通修", null);
        var computerCls = SectionClassifier.classify(computer, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.GENERAL_REQUIRED, computerCls.primaryTab());
        assertEquals(SectionSubTab.COMPUTER, computerCls.generalRequiredSubTab());
    }

    @Test
    void classifiesPublicSubTabsAlignedWithXknju() {
        var generalEdu = section(1, "00200501", "科学哲学导论", "哲学学院", "通识", null);
        var generalCls = SectionClassifier.classify(generalEdu, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.PUBLIC, generalCls.primaryTab());
        assertEquals(SectionSubTab.GENERAL_EDU, generalCls.publicSubTab());

        var sciLight = section(2, "00200888", "量子计算前沿（科学之光）", "物理学院", "通识", null);
        var sciCls = SectionClassifier.classify(sciLight, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.PUBLIC, sciCls.primaryTab());
        assertEquals(SectionSubTab.SCIENCE_LIGHT, sciCls.publicSubTab());

        var pubElec = section(3, "99000101", "交响乐赏析", "艺术学院", "公共课程", null);
        var pubCls = SectionClassifier.classify(pubElec, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.PUBLIC, pubCls.primaryTab());
        assertEquals(SectionSubTab.PUBLIC_ELECTIVE, pubCls.publicSubTab());
    }

    @Test
    void distinguishesMajorCrossMajorAndDualAttribution() {
        var seCore = section(1, "25000101", "人机交互系统", "软件学院", "核心", "软件工程");
        var seAttr = List.of(attr(20, "学科专业 / 专业核心"));
        var seCls = SectionClassifier.classify(seCore, SE_STUDENT, seAttr, false);
        assertEquals(SectionTab.MAJOR, seCls.primaryTab());

        var cross = section(2, "12000201", "金融计量学", "商学院", "核心", "金融学");
        var crossCls = SectionClassifier.classify(cross, SE_STUDENT, List.of(), false);
        assertEquals(SectionTab.CROSS_MAJOR, crossCls.primaryTab());

        // Dual attribution: both in major pool and 思政选择性必修
        var dual = section(3, "11000301", "中国通史（四）", "历史学院", "思政选择性必修", "历史学");
        var dualAttr =
                List.of(
                        attr(30, "学科专业 / 专业核心"),
                        attr(31, "通修课程 / 思政选择性必修"));
        var dualCls =
                SectionClassifier.classify(dual, new Student("历史学", 2024), dualAttr, false);
        assertEquals(SectionTab.MAJOR, dualCls.primaryTab());
        assertTrue(dualCls.tabs().contains(SectionTab.MAJOR));
        assertTrue(dualCls.tabs().contains(SectionTab.GENERAL_REQUIRED));
        assertEquals(SectionSubTab.POLITICS_MILITARY, dualCls.generalRequiredSubTab());
    }

    @Test
    void classifiesCategoryPathsForGapShortcutsAndProgressJump() {
        var r1 = SectionClassifier.classifyCategory("通修课程 / 思政选择性必修", "思政选择性必修");
        assertEquals(SectionTab.GENERAL_REQUIRED, r1.tab());
        assertEquals(SectionSubTab.POLITICS_MILITARY, r1.subTab());

        var r2 = SectionClassifier.classifyCategory("通识课程 / 自然科学与技术", "自然科学与技术");
        assertEquals(SectionTab.PUBLIC, r2.tab());
        assertEquals(SectionSubTab.GENERAL_EDU, r2.subTab());

        var r3 = SectionClassifier.classifyCategory("体育课程", "体育");
        assertEquals(SectionTab.PE, r3.tab());
        assertNull(r3.subTab());

        var r4 = SectionClassifier.classifyCategory("学科专业 / 专业核心", "专业核心");
        assertEquals(SectionTab.MAJOR, r4.tab());
    }

    private static Section section(
            long id,
            String code,
            String name,
            String dept,
            String category,
            String requiredMajor) {
        return new Section(
                id,
                1,
                id * 10,
                code,
                name,
                BigDecimal.valueOf(2),
                dept,
                category,
                "",
                "教师",
                "01",
                "鼓楼校区",
                60,
                20,
                requiredMajor,
                null,
                NOW.minusDays(1),
                NOW.plusDays(1),
                null,
                null,
                TimeKind.FIXED,
                SectionStatus.PUBLISHED,
                null,
                "",
                "考试",
                "",
                null);
    }

    private static Attribution attr(long catId, String path) {
        return new Attribution(
                catId, path, "POOL", BigDecimal.valueOf(2), true, "", BigDecimal.valueOf(2));
    }
}
