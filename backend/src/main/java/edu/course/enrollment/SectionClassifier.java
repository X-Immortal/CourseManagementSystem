package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.program.ProgramModels.Attribution;
import edu.course.progress.ProgressModels;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic student-relative classifier mapping sections and curriculum nodes
 * to the 6 primary tabs and secondary sub-tabs aligned with xk.nju.edu.cn.
 */
final class SectionClassifier {
    private SectionClassifier() {}

    record Classification(
            SectionTab primaryTab,
            Set<SectionTab> tabs,
            SectionSubTab publicSubTab,
            SectionSubTab generalRequiredSubTab) {

        boolean matches(SectionTab tab, SectionSubTab subTab) {
            if (tab == null) return true;
            if (!tabs.contains(tab)) return false;
            if (subTab == null) return true;
            if (tab == SectionTab.PUBLIC) {
                return publicSubTab == subTab;
            }
            if (tab == SectionTab.GENERAL_REQUIRED) {
                return generalRequiredSubTab == subTab;
            }
            return true;
        }

        SectionSubTab subTabFor(SectionTab tab) {
            if (tab == SectionTab.PUBLIC) return publicSubTab;
            if (tab == SectionTab.GENERAL_REQUIRED) return generalRequiredSubTab;
            return null;
        }
    }

    record TabRoute(SectionTab tab, SectionSubTab subTab) {}

    static boolean isDegradedPlan(ProgressModels.Overview overview) {
        if (overview == null || overview.categories() == null || overview.categories().isEmpty()) {
            return true;
        }
        return overview.categories().stream().noneMatch(c -> c.poolCourses() > 0);
    }

    static Classification classify(
            Section section,
            Student profile,
            List<Attribution> attributions,
            boolean degradedPlan) {
        String code = safe(section.code());
        String name = safe(section.name());
        String dept = safe(section.department());
        String cat = safe(section.category());
        String desc = safe(section.description());
        List<Attribution> attrs = attributions == null ? List.of() : attributions;

        // 1. PE (体育)
        if (isPe(code, name, dept, cat, attrs)) {
            return new Classification(SectionTab.PE, EnumSet.of(SectionTab.PE), null, null);
        }

        // 2. YUEDU (悦读)
        if (isYuedu(name, cat, attrs)) {
            return new Classification(SectionTab.YUEDU, EnumSet.of(SectionTab.YUEDU), null, null);
        }

        boolean majorHit = isMajor(section, profile, dept, cat, attrs, degradedPlan);
        boolean generalReqHit = isGeneralRequired(code, name, dept, cat, attrs);

        // Dual-attribution case (e.g. a history major course also in 思政选择性必修)
        if (majorHit && generalReqHit) {
            SectionSubTab grSub = resolveGeneralRequiredSubTab(code, name, dept, cat, attrs);
            return new Classification(
                    SectionTab.MAJOR,
                    EnumSet.of(SectionTab.MAJOR, SectionTab.GENERAL_REQUIRED),
                    null,
                    grSub);
        }

        // 3. GENERAL_REQUIRED (通修)
        if (generalReqHit) {
            SectionSubTab grSub = resolveGeneralRequiredSubTab(code, name, dept, cat, attrs);
            return new Classification(
                    SectionTab.GENERAL_REQUIRED,
                    EnumSet.of(SectionTab.GENERAL_REQUIRED),
                    null,
                    grSub);
        }

        // 4. PUBLIC (公共)
        if (isPublic(code, cat, attrs)) {
            SectionSubTab pubSub = resolvePublicSubTab(code, name, cat, desc, attrs);
            return new Classification(
                    SectionTab.PUBLIC, EnumSet.of(SectionTab.PUBLIC), pubSub, null);
        }

        // 5. MAJOR (专业)
        if (majorHit) {
            return new Classification(SectionTab.MAJOR, EnumSet.of(SectionTab.MAJOR), null, null);
        }

        // 6. CROSS_MAJOR (跨专业)
        return new Classification(
                SectionTab.CROSS_MAJOR, EnumSet.of(SectionTab.CROSS_MAJOR), null, null);
    }

    static TabRoute classifyCategory(String categoryPath, String categoryName) {
        String text = (safe(categoryPath) + " " + safe(categoryName)).trim();
        if (containsAny(text, "体育")) {
            return new TabRoute(SectionTab.PE, null);
        }
        if (containsAny(text, "悦读", "经典导读", "DIY研读", "DIY 研读")) {
            return new TabRoute(SectionTab.YUEDU, null);
        }
        if (isGeneralRequiredPath(text)) {
            SectionSubTab sub = resolveGeneralRequiredSubTabFromText(text);
            return new TabRoute(SectionTab.GENERAL_REQUIRED, sub);
        }
        if (containsAny(text, "科学之光")) {
            return new TabRoute(SectionTab.PUBLIC, SectionSubTab.SCIENCE_LIGHT);
        }
        if (containsAny(text, "通识", "导学", "研讨")) {
            return new TabRoute(SectionTab.PUBLIC, SectionSubTab.GENERAL_EDU);
        }
        if (containsAny(text, "公共选修", "公选", "公共课程", "美育", "劳育", "创新创业")) {
            return new TabRoute(SectionTab.PUBLIC, SectionSubTab.PUBLIC_ELECTIVE);
        }
        if (containsAny(text, "跨专业", "跨院系")) {
            return new TabRoute(SectionTab.CROSS_MAJOR, null);
        }
        return new TabRoute(SectionTab.MAJOR, null);
    }

    static SectionSubTab defaultSubTab(SectionTab tab) {
        if (tab == SectionTab.PUBLIC) return SectionSubTab.GENERAL_EDU;
        if (tab == SectionTab.GENERAL_REQUIRED) return SectionSubTab.MATH;
        return null;
    }

    private static boolean isPe(
            String code, String name, String dept, String cat, List<Attribution> attrs) {
        if (containsAny(dept, "体育部", "体育科学研究所")) return true;
        if (anyAttrPathContains(attrs, "体育")) return true;
        if (code.startsWith("000001")) return true;
        return containsAny(name, "体育") && containsAny(cat, "公共", "通修", "体育");
    }

    private static boolean isYuedu(String name, String cat, List<Attribution> attrs) {
        if (anyAttrPathContains(attrs, "悦读", "经典导读", "DIY研读", "DIY 研读")) return true;
        return containsAny(name, "悦读", "经典导读", "DIY研读", "DIY 研读")
                || containsAny(cat, "悦读", "经典导读", "DIY研读", "DIY 研读");
    }

    private static boolean isGeneralRequired(
            String code, String name, String dept, String cat, List<Attribution> attrs) {
        if ("通修".equals(cat) || "思政选择性必修".equals(cat)) return true;
        for (var attr : attrs) {
            if (isGeneralRequiredPath(safe(attr.categoryPath()))) return true;
        }
        if (code.startsWith("000") || code.startsWith("001")) {
            if (containsAny(dept, "马克思主义", "大学外语", "武装部", "军事")) return true;
            if (containsAny(dept, "数学")
                    && containsAny(name, "微积分", "线性代数", "高等数学", "概率", "大学数学")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGeneralRequiredPath(String path) {
        if (containsAny(path, "通识", "公选", "公共选修")) return false;
        if (containsAny(
                path, "通修", "思政", "思想政治", "大学英语", "公共外语", "大学数学", "军事", "国家安全")) {
            return true;
        }
        return containsAny(path, "计算机")
                && !containsAny(path, "专业", "核心", "方向", "学科", "毕业");
    }

    private static SectionSubTab resolveGeneralRequiredSubTab(
            String code, String name, String dept, String cat, List<Attribution> attrs) {
        StringBuilder combined = new StringBuilder();
        for (var attr : attrs) {
            combined.append(' ').append(safe(attr.categoryPath()));
        }
        String attrText = combined.toString();

        if ("思政选择性必修".equals(cat)
                || containsAny(dept, "马克思主义", "武装部", "军事")
                || containsAny(
                        attrText, "思政", "思想政治", "军事", "国家安全", "形势与政策")
                || containsAny(
                        name,
                        "思政",
                        "思想道德",
                        "中国近现代史",
                        "马克思主义",
                        "毛泽东",
                        "习近平",
                        "军事",
                        "国家安全",
                        "形势与政策")) {
            return SectionSubTab.POLITICS_MILITARY;
        }
        if (containsAny(dept, "大学外语")
                || containsAny(attrText, "大学英语", "公共外语", "外语")
                || containsAny(name, "大学英语", "学术英语", "英语")) {
            return SectionSubTab.ENGLISH;
        }
        if (containsAny(attrText, "计算机")
                || containsAny(name, "大学计算机", "程序设计基础", "计算思维", "计算机基础")
                || name.toLowerCase(Locale.ROOT).contains("python")) {
            return SectionSubTab.COMPUTER;
        }
        if (containsAny(attrText, "大学数学", "数学")
                || containsAny(dept, "数学")
                || containsAny(name, "微积分", "线性代数", "高等数学", "概率", "大学数学", "数学分析")) {
            return SectionSubTab.MATH;
        }
        if (code.startsWith("000000")) {
            return SectionSubTab.POLITICS_MILITARY;
        }
        return SectionSubTab.MATH;
    }

    private static SectionSubTab resolveGeneralRequiredSubTabFromText(String text) {
        if (containsAny(text, "思政", "思想政治", "军事", "国家安全", "形势与政策")) {
            return SectionSubTab.POLITICS_MILITARY;
        }
        if (containsAny(text, "英语", "外语")) {
            return SectionSubTab.ENGLISH;
        }
        if (containsAny(text, "计算机")) {
            return SectionSubTab.COMPUTER;
        }
        return SectionSubTab.MATH;
    }

    private static boolean isPublic(String code, String cat, List<Attribution> attrs) {
        if (anyAttrPathContains(
                attrs, "通识", "科学之光", "公共选修", "公选", "导学", "研讨", "美育", "劳育", "创新创业")) {
            return true;
        }
        if (containsAny(cat, "通识", "导学", "研讨", "科学之光", "公共课程", "公选")) {
            return true;
        }
        return code.startsWith("002")
                || code.startsWith("003")
                || code.startsWith("004")
                || code.startsWith("006");
    }

    private static SectionSubTab resolvePublicSubTab(
            String code, String name, String cat, String desc, List<Attribution> attrs) {
        if (anyAttrPathContains(attrs, "科学之光")
                || containsAny(cat, "科学之光")
                || containsAny(name, "科学之光")
                || containsAny(desc, "科学之光")) {
            return SectionSubTab.SCIENCE_LIGHT;
        }
        if (containsAny(cat, "通识", "导学", "研讨")
                || anyAttrPathContains(attrs, "通识", "导学", "研讨")
                || code.startsWith("002")
                || code.startsWith("003")
                || code.startsWith("004")
                || code.startsWith("006")) {
            return SectionSubTab.GENERAL_EDU;
        }
        return SectionSubTab.PUBLIC_ELECTIVE;
    }

    private static boolean isMajor(
            Section section,
            Student profile,
            String dept,
            String cat,
            List<Attribution> attrs,
            boolean degradedPlan) {
        for (var attr : attrs) {
            String path = safe(attr.categoryPath());
            if (containsAny(
                    path,
                    "学科专业",
                    "学科基础",
                    "专业核心",
                    "专业方向",
                    "专业选修",
                    "专业任选",
                    "专业平台",
                    "专业课",
                    "毕业论文",
                    "毕业设计",
                    "综合实践",
                    "核心",
                    "平台")) {
                if (!containsAny(path, "通修", "通识", "公共选修", "公选", "跨专业", "体育", "悦读")) {
                    return true;
                }
            }
        }
        String studentMajor = profile == null ? "" : safe(profile.major());
        if (!studentMajor.isEmpty() && studentMajor.equals(safe(section.requiredMajor()))) {
            return true;
        }
        if (degradedPlan && !studentMajor.isEmpty() && departmentMatchesMajor(dept, studentMajor)) {
            return containsAny(cat, "核心", "平台", "选修", "学科专业", "多元发展", "专业");
        }
        return false;
    }

    private static boolean departmentMatchesMajor(String dept, String major) {
        if (dept.isEmpty() || major.isEmpty()) return false;
        if (dept.contains(major) || major.contains(dept)) return true;
        String prefix = major.length() >= 2 ? major.substring(0, 2) : major;
        return dept.contains(prefix);
    }

    private static boolean anyAttrPathContains(List<Attribution> attrs, String... keywords) {
        for (var attr : attrs) {
            if (containsAny(safe(attr.categoryPath()), keywords)) return true;
        }
        return false;
    }

    private static boolean containsAny(String text, String... keywords) {
        if (text == null || text.isEmpty()) return false;
        for (String kw : keywords) {
            if (text.contains(kw)) return true;
        }
        return false;
    }

    private static String safe(String s) {
        return s == null ? "" : s.strip();
    }
}
