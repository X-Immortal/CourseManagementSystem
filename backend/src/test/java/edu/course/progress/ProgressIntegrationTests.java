package edu.course.progress;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class ProgressIntegrationTests extends IntegrationSupport {
    private static final long CURRENT_TERM = 3;
    private static final long PAST_TERM = 1;

    @Test
    void seededRealDataShowsChoiceDedupeAdvisoryOverlapAndAvailability() throws Exception {
        var se2024 = login("student", "student");
        var autumn = progress(se2024, CURRENT_TERM);
        assertThat(autumn.path("version").path("code").asText()).isEqualTo("SE-2024");
        assertThat(autumn.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("105");
        assertThat(autumn.path("counts").path("completedCourses").asInt()).isEqualTo(55);
        assertThat(autumn.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("45");
        assertThat(autumn.path("confirmed").size()).isEqualTo(57);
        assertThat(autumn.path("pendingRecognition").asInt()).isEqualTo(2);
        assertThat(autumn.path("studying").size()).isEqualTo(1);

        var pe = recorded(autumn, 1, "00040160");
        assertThat(pe.path("catalogCredits").decimalValue()).isEqualByComparingTo("0.75");
        assertThat(pe.path("recognizedCredits").decimalValue()).isEqualByComparingTo("1");
        assertThat(pe.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("1");
        assertThat(pe.path("contributionStatus").asText()).isEqualTo("COUNTED");
        assertThat(pe.path("matchedCategories").valueStream()
                .map(m -> m.path("matchSource").asText()).toList()).containsExactly("RULE");
        assertThat(pe.path("matchedCategories").get(0).path("categoryPath").asText()).contains("体育课");
        var peCategory = category(autumn, "体育课");
        assertThat(peCategory.path("status").asText()).isEqualTo("SATISFIED");
        assertThat(peCategory.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("4");
        assertThat(peCategory.path("counts").path("completedCourses").asInt()).isEqualTo(4);

        var core = category(autumn, "专业核心课程");
        assertThat(core.path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(core.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("11");
        assertThat(core.path("counts").path("remainingCourses").asInt()).isEqualTo(4);
        assertThat(core.path("studyingRequired").size()).isEqualTo(1);
        assertThat(core.path("studyingRequired").get(0).path("code").asText()).isEqualTo("25000340");
        assertThat(core.path("actionableMissing").valueStream().map(n -> n.path("code").asText()).toList())
                .doesNotContain("25000340").hasSize(3);
        assertThat(core.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("18");

        var yuedu = category(autumn, "悦读经典计划");
        assertThat(yuedu.path("choiceMode").asText()).isEqualTo("CHOOSE_K");
        assertThat(yuedu.path("status").asText()).isEqualTo("SATISFIED");
        var classic = category(autumn, "经典导读（三个不同单元）");
        assertThat(classic.path("choiceMode").asText()).isEqualTo("CHOOSE_K");
        assertThat(classic.path("minSubgroups").asInt()).isEqualTo(3);
        assertThat(classic.path("status").asText()).isEqualTo("SATISFIED");
        var diy = category(autumn, "DIY 研读");
        assertThat(diy.path("status").asText()).isEqualTo("ALTERNATIVE_NOT_NEEDED");
        assertThat(diy.path("satisfiedBy").asText()).contains("经典导读");

        var sharedStudent = login("student", "student2");
        var se2025 = progress(sharedStudent, CURRENT_TERM);
        assertThat(se2025.path("version").path("code").asText()).isEqualTo("SE-2025");
        assertThat(se2025.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("14");
        assertThat(se2025.path("counts").path("completedCourses").asInt()).isEqualTo(5);
        assertThat(se2025.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("136");
        var basics = category(se2025, "学科基础课程");
        assertThat(basics.path("choiceMode").asText()).isEqualTo("CHOOSE_K");
        assertThat(basics.path("minSubgroups").asInt()).isEqualTo(1);
        assertThat(basics.path("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(basics.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("3");
        assertThat(basics.path("counts").path("remainingCourses").asInt()).isEqualTo(1);
        var planA = category(se2025, "教学方案A");
        var planB = category(se2025, "教学方案B");
        assertThat(planA.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("3");
        assertThat(planA.path("counts").path("remainingCourses").asInt()).isEqualTo(1);
        assertThat(planA.path("actionableMissing").get(0).path("code").asText()).isEqualTo("25000400");
        assertThat(planB.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("7");
        assertThat(planB.path("counts").path("remainingCourses").asInt()).isEqualTo(2);
        for (var row : se2025.path("confirmed")) {
            assertThat(row.path("totalCreditContribution").decimalValue()).isPositive();
            assertThat(row.path("matchedCategories").size()).isGreaterThanOrEqualTo(2);
            for (var match : row.path("matchedCategories")) {
                assertThat(match.path("categoryPath").asText()).doesNotContain("跨专业选修课程");
            }
        }
        var advisory = category(se2025, "保研建议（专业核心课程 48 学分）");
        assertThat(advisory.path("requirementLevel").asText()).isEqualTo("ADVISORY");
        assertThat(advisory.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("48");
        assertThat(category(se2025, "专业核心课程").path("counts").path("remainingCredits").decimalValue())
                .isEqualByComparingTo("29");

        var history = login("student", "student3");
        var historyOverview = progress(history, CURRENT_TERM);
        assertThat(historyOverview.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("3");
        var tongshi = recorded(historyOverview, 1, "02000100D");
        assertThat(tongshi.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("3");
        assertThat(tongshi.path("matchedCategories").valueStream()
                .map(m -> m.path("categoryPath").asText()).toList())
                .anyMatch(p -> p.contains("专业核心课程"))
                .anyMatch(p -> p.contains("思政选择性必修课程包"));

        var strong = login("student", "student4");
        var strongOverview = progress(strong, CURRENT_TERM);
        assertThat(strongOverview.path("version").path("code").asText()).isEqualTo("HIST-QJ-2024");
        var second = category(strongOverview, "第二外语");
        assertThat(second.path("choiceMode").asText()).isEqualTo("CHOOSE_K");
        assertThat(second.path("minSubgroups").asInt()).isEqualTo(1);
        var french = category(strongOverview, "法语（第二外语）");
        assertThat(line(french, "actionableMissing", "02111220A").path("offeringStatus").asText())
                .isEqualTo("OFFERED_CURRENT_TERM");
        var frenchTwo = line(french, "actionableMissing", "02111220B");
        assertThat(frenchTwo.path("offeringStatus").asText()).isEqualTo("OFFERED_HISTORICALLY");
        assertThat(frenchTwo.path("offeringTermName").asText()).contains("第二学期");
        var german = category(strongOverview, "德语（第二外语）");
        assertThat(line(german, "actionableMissing", "02111240A").path("offeringStatus").asText())
                .isEqualTo("OFFERED_CURRENT_TERM");
        assertThat(line(german, "actionableMissing", "02111240B").path("offeringStatus").asText())
                .isEqualTo("OFFERED_HISTORICALLY");
    }

    @Test
    void choosingOnePathSatisfiesTheParentAndMarksTheOtherPathNotNeeded() throws Exception {
        long version = versionId("SE-2025");
        bind(version);
        for (String code : List.of("25000060", "25000310", "25000530", "25000630A", "25000700")) {
            register(student.id(), PAST_TERM, courseId(code), null);
        }
        var before = progress(student, CURRENT_TERM);
        assertThat(before.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("14");
        assertThat(category(before, "教学方案A").path("counts").path("remainingCredits").decimalValue())
                .isEqualByComparingTo("3");
        assertThat(category(before, "教学方案B").path("counts").path("remainingCredits").decimalValue())
                .isEqualByComparingTo("7");

        register(student.id(), PAST_TERM, courseId("25000400"), null);
        var after = progress(student, CURRENT_TERM);
        assertThat(after.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("17");
        assertThat(category(after, "教学方案A").path("status").asText()).isEqualTo("SATISFIED");
        assertThat(category(after, "学科基础课程").path("status").asText()).isEqualTo("SATISFIED");
        assertThat(category(after, "学科基础课程").path("counts").path("remainingCredits").decimalValue())
                .isEqualByComparingTo("0");
        var other = category(after, "教学方案B");
        assertThat(other.path("status").asText()).isEqualTo("ALTERNATIVE_NOT_NEEDED");
        assertThat(other.path("satisfiedBy").asText()).contains("教学方案A");
        assertThat(other.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("0");
        assertThat(other.path("actionableMissing").size()).isZero();
    }

    @Test
    void ruleCapsKeepThePassedFactButOnlyAllocateTheFirstFourCredits() throws Exception {
        long term = term();
        List<Long> courses = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            courses.add(call(admin, "POST", "/admin/courses", Map.of(
                    "code", "PE-" + UUID.randomUUID(), "name", "体育专项 " + i,
                    "credits", new BigDecimal("0.75"), "department", "体育部", "category", "通修",
                    "description", "体育专项"), 200).asLong());
        }
        var category = categoryForm("体育专项", 4, 4, List.of(), List.of(rule("department", "体育部",
                "creditOverride", 1, "maxCourses", 4, "ruleNote", "体育专项最多计 4 门")), List.of());
        long version = program(category);
        bind(version);
        for (long course : courses) register(student.id(), term, course, null);
        var overview = progress(student, term);
        assertThat(overview.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("4");
        assertThat(overview.path("counts").path("completedCourses").asInt()).isEqualTo(4);
        Map<String, Integer> statuses = new HashMap<>();
        for (var row : overview.path("confirmed")) {
            statuses.merge(row.path("contributionStatus").asText(), 1, Integer::sum);
            if (row.path("contributionStatus").asText().equals("CAP_REACHED")) {
                assertThat(row.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("0");
                assertThat(row.path("recognizedCredits").decimalValue()).isEqualByComparingTo("1");
            }
        }
        assertThat(statuses).containsEntry("COUNTED", 4).containsEntry("CAP_REACHED", 1);
        assertThat(category(overview, "体育专项").path("status").asText()).isEqualTo("SATISFIED");
    }

    @Test
    void repeatedPhysicalEducationCourseCountsWithinFirstFourAndCapsFromFifth() throws Exception {
        long t1 = term("2024-09-01");
        long t2 = term("2025-02-17");
        long t3 = term("2025-09-01");
        long t4 = term("2026-02-23");
        long t5 = term("2026-09-01");
        long pingPong = call(admin, "POST", "/admin/courses", Map.of(
                "code", "PE-PP-" + UUID.randomUUID(), "name", "乒乓球初级",
                "credits", new BigDecimal("0.75"), "department", "体育部", "category", "通修",
                "description", "体育专项"), 200).asLong();
        long basketball = call(admin, "POST", "/admin/courses", Map.of(
                "code", "PE-BB-" + UUID.randomUUID(), "name", "篮球初级",
                "credits", new BigDecimal("0.75"), "department", "体育部", "category", "通修",
                "description", "体育专项"), 200).asLong();
        long fan = call(admin, "POST", "/admin/courses", Map.of(
                "code", "PE-FN-" + UUID.randomUUID(), "name", "功夫扇",
                "credits", new BigDecimal("0.75"), "department", "体育部", "category", "通修",
                "description", "体育专项"), 200).asLong();
        var category = categoryForm("体育专项", 4, 4, List.of(), List.of(rule("department", "体育部",
                "creditOverride", 1, "maxCourses", 4, "ruleNote", "体育专项最多计 4 门")), List.of());
        long version = program(category);
        bind(version);
        register(student.id(), t1, pingPong, null);
        register(student.id(), t2, pingPong, null);
        register(student.id(), t3, basketball, null);
        register(student.id(), t4, fan, null);

        var four = progress(student, t4);
        assertThat(four.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("4");
        assertThat(four.path("counts").path("completedCourses").asInt()).isEqualTo(4);
        assertThat(four.path("confirmed").valueStream().map(r -> r.path("contributionStatus").asText()).toList())
                .containsExactly("COUNTED", "COUNTED", "COUNTED", "COUNTED");
        assertThat(category(four, "体育专项").path("status").asText()).isEqualTo("SATISFIED");

        register(student.id(), t5, pingPong, null);
        var five = progress(student, t5);
        assertThat(five.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("4");
        assertThat(five.path("counts").path("completedCourses").asInt()).isEqualTo(4);
        assertThat(five.path("confirmed").get(0).path("contributionStatus").asText()).isEqualTo("CAP_REACHED");
    }

    @Test
    void courseGroupRuleCanSatisfyAConditionWithoutAddingTotalCredits() throws Exception {
        long term = term();
        long course = course();
        String groupCode = "G-" + UUID.randomUUID();
        var created = call(admin, "PUT", "/admin/programs/course-groups", List.of(Map.of(
                "code", groupCode, "name", "条件课程包", "description", "仅用于条件测试",
                "courseIds", List.of(course))), 200);
        long group = created.valueStream().filter(g -> g.path("code").asText().equals(groupCode))
                .findFirst().orElseThrow().path("id").asLong();
        var category = categoryForm("仅满足条件", 2, 1, List.of(), List.of(rule(
                "courseGroupId", group, "countsTowardTotal", false, "ruleNote", "仅满足条件，不额外计分")), List.of());
        long version = program(category);
        bind(version);
        long result = register(student.id(), term, course, null);
        var overview = progress(student, term);
        assertThat(overview.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("0");
        assertThat(category(overview, "仅满足条件").path("status").asText()).isEqualTo("SATISFIED");
        var row = overview.path("confirmed").get(0);
        assertThat(row.path("id").asLong()).isEqualTo(result);
        assertThat(row.path("contributionStatus").asText()).isEqualTo("CONDITION_ONLY");
        assertThat(row.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("0");
        assertThat(row.path("matchedCategories").get(0).path("countsTowardTotal").asBoolean()).isFalse();
    }

    @Test
    void aConfirmedResultSnapshotsEveryMatchedNodeAndStaysTraceableAfterPlanChanges() throws Exception {
        long earlier = term("2020-01-06");
        long course = course();
        var first = program(
                categoryForm("节点一", 2, 1, List.of(pool(course, true, null)), List.of(), List.of()),
                categoryForm("节点二", 2, 1, List.of(pool(course, true, null)), List.of(), List.of()));
        bind(first);
        register(student.id(), earlier, course, null);
        var before = progress(student, earlier).path("confirmed").get(0);
        assertThat(before.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("2");
        assertThat(before.path("matchedCategories").size()).isEqualTo(2);
        assertThat(before.path("snapshots").size()).isEqualTo(2);
        var snapshots = before.path("snapshots").deepCopy();
        assertThat(before.path("snapshots").valueStream().map(s -> s.path("versionCode").asText()).toList())
                .containsOnly(db.sql("SELECT code FROM program_version WHERE id=?").param(first)
                        .query(String.class).single());

        call(admin, "PUT", "/admin/courses/" + course, Map.of("code", "REV-" + UUID.randomUUID(),
                "name", "修订后的课程", "credits", 3, "category", "选修", "department", "测试学院",
                "description", "目录修订"), 200);
        var revised = program(categoryForm("新节点", 3, 1, List.of(pool(course, true, null)), List.of(), List.of()));
        bind(revised);
        var after = progress(student, earlier);
        assertThat(after.path("confirmed").get(0).path("snapshots")).isEqualTo(snapshots);
        assertThat(after.path("confirmed").get(0).path("matchedCategories").size()).isEqualTo(1);
        assertThat(after.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("2");
        var overviewBefore = progress(student, earlier);
        assertThat(overviewBefore.path("confirmed").get(0).path("snapshots").size()).isEqualTo(2);
    }

    @Test
    void manualRecognitionRecordsItsOwnCategoryCreditsAndNote() throws Exception {
        long term = term();
        long course = course();
        var category = categoryForm("个案认定", 5, 1, List.of(), List.of(), List.of());
        long version = program(category);
        bind(version);
        long categoryId = category(version, "个案认定").path("id").asLong();
        long result = register(student.id(), term, course, Map.of(
                "manualCategoryId", categoryId, "manualCredits", 5, "manualRuleNote", "校外课程特批认定"));
        var overview = progress(student, term);
        assertThat(overview.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("5");
        var row = overview.path("confirmed").get(0);
        assertThat(row.path("id").asLong()).isEqualTo(result);
        assertThat(row.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("5");
        assertThat(row.path("matchedCategories").size()).isEqualTo(1);
        assertThat(row.path("matchedCategories").get(0).path("matchSource").asText()).isEqualTo("MANUAL");
        assertThat(row.path("matchedCategories").get(0).path("ruleNote").asText()).contains("校外课程特批认定");
        assertThat(row.path("snapshots").get(0).path("matchSource").asText()).isEqualTo("MANUAL");
        assertThat(row.path("snapshots").get(0).path("recognizedCredits").decimalValue()).isEqualByComparingTo("5");

        call(admin, "POST", "/admin/results/" + result + "/correct", Map.of(
                "grade", Map.of("score", 91, "passed", true), "reason", "复核",
                "decision", Map.of("manualCategoryId", categoryId, "manualCredits", 4)), 400);
        call(admin, "POST", "/admin/results/" + result + "/correct", Map.of(
                "grade", Map.of("score", 91, "passed", true), "reason", "按原始依据复核"), 200);
        var after = progress(student, term);
        var corrected = after.path("confirmed").get(0);
        assertThat(corrected.path("totalCreditContribution").decimalValue()).isEqualByComparingTo("5");
        assertThat(corrected.path("matchedCategories").get(0).path("matchSource").asText()).isEqualTo("MANUAL");
    }

    @Test
    void gapSearchExcludesTheCourseAlreadyStudyingAndUsesActionableCandidates() throws Exception {
        var seeded = login("student", "student");
        var overview = progress(seeded, CURRENT_TERM);
        var core = category(overview, "专业核心课程");
        long coreId = core.path("id").asLong();
        long hci = courseId("25000340");
        assertThat(core.path("studyingRequired").get(0).path("code").asText()).isEqualTo("25000340");

        var withoutGap = query(seeded, "/student/sections",
                Map.of("termId", CURRENT_TERM, "courseId", hci, "size", 50));
        assertThat(withoutGap.path("total").asLong()).isGreaterThan(0);
        var withGap = query(seeded, "/student/sections",
                Map.of("termId", CURRENT_TERM, "courseId", hci, "categoryId", coreId, "size", 50));
        assertThat(withGap.path("total").asLong()).isZero();

        var gaps = query(seeded, "/student/enrollment-gaps", Map.of("termId", CURRENT_TERM));
        assertThat(gaps.valueStream().map(g -> g.path("id").asLong()).toList()).contains(coreId);
        long peId = category(overview, "体育课").path("id").asLong();
        assertThat(gaps.valueStream().map(g -> g.path("id").asLong()).toList()).doesNotContain(peId);
        var advanced = login("student", "student2");
        long advisoryId =
                category(progress(advanced, CURRENT_TERM), "保研建议（专业核心课程 48 学分）").path("id").asLong();
        assertThat(gaps.valueStream().map(g -> g.path("id").asLong()).toList())
                .doesNotContain(advisoryId);
    }

    private JsonNode category(long version, String name) throws Exception {
        var plan = call(admin, "GET", "/admin/programs/" + version, null, 200);
        var found = plan.path("categories").valueStream()
                .filter(c -> c.path("name").asText().equals(name)).findFirst().orElseThrow();
        return found;
    }

    private JsonNode progress(Session session, long term) throws Exception {
        return query(session, "/student/progress", Map.of("termId", term));
    }

    private JsonNode category(JsonNode overview, String name) {
        return overview.path("categories").valueStream()
                .filter(c -> c.path("name").asText().equals(name)).findFirst().orElseThrow();
    }

    private JsonNode recorded(JsonNode overview, int ignored, String code) {
        return overview.path("confirmed").valueStream()
                .filter(r -> r.path("courseCode").asText().equals(code)).findFirst().orElseThrow();
    }

    private JsonNode line(JsonNode category, String field, String code) {
        return category.path(field).valueStream()
                .filter(l -> l.path("code").asText().equals(code)).findFirst().orElseThrow();
    }

    private long versionId(String code) {
        return db.sql("SELECT id FROM program_version WHERE code=?").param(code).query(Long.class).single();
    }

    private long courseId(String code) {
        return db.sql("SELECT id FROM course WHERE code=?").param(code).query(Long.class).single();
    }

    private void bind(long version) throws Exception {
        call(admin, "PUT", "/admin/programs/students/" + student.id(), Map.of("versionId", version), 200);
    }

    private Map<String, Object> pool(long course, boolean required, BigDecimal override) {
        var p = new LinkedHashMap<String, Object>();
        p.put("courseId", course);
        p.put("required", required);
        if (override != null) p.put("creditOverride", override);
        p.put("countsTowardTotal", true);
        p.put("ruleNote", "按方案认定");
        return p;
    }

    private Map<String, Object> rule(Object... pairs) {
        var r = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) r.put((String) pairs[i], pairs[i + 1]);
        return r;
    }

    private Map<String, Object> categoryForm(
            String name, int minCredits, int minCourses,
            List<Map<String, Object>> courses, List<Map<String, Object>> rules,
            List<Map<String, Object>> children) {
        var c = new LinkedHashMap<String, Object>();
        c.put("name", name);
        c.put("minCredits", minCredits);
        c.put("minCourses", minCourses);
        c.put("notes", "");
        c.put("choiceMode", "ALL");
        c.put("minSubgroups", 0);
        c.put("requirementLevel", "GRADUATION");
        c.put("courses", courses);
        c.put("rules", rules);
        c.put("children", children);
        return c;
    }

    @SafeVarargs
    private long program(Map<String, Object>... categories) throws Exception {
        return call(admin, "POST", "/admin/programs", Map.of(
                "code", "IT-" + UUID.randomUUID(), "name", "集成测试方案", "major", "软件工程",
                "entryYear", 2024, "studyType", "本科", "minCredits", 4, "notes", "",
                "categories", List.of(categories)), 200).asLong();
    }

    private long register(long studentId, long term, long course, Map<String, Object> decision) throws Exception {
        var payload = new HashMap<String, Object>();
        payload.put("studentId", studentId);
        payload.put("termId", term);
        payload.put("courseId", course);
        payload.put("grade", Map.of("gradeLabel", "通过", "passed", true));
        if (decision != null) payload.put("decision", decision);
        return call(admin, "POST", "/admin/results", payload, 200).asLong();
    }
}
