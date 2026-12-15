package edu.course.results;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class ResultIntegrationTests extends IntegrationSupport {
    @Test
    void teacherDraftSubmissionReturnAndConfirmationKeepOneAttemptAndHideUnconfirmedGrades() throws Exception {
        long term = term(), course = course();
        bind(program(course, 2));
        long section = section(term, course, teacher, 3, List.of());
        publish(section);
        enroll(student, section);
        String path = teacherPath(section);
        call(teacher2, "PUT", path, grade(74), 403);
        call(teacher, "PUT", "/teacher/results/sections/" + section + "/students/" + student2.id(), grade(74), 409);
        call(teacher, "PUT", path, Map.of("passed", true), 400);
        assertThat(count("SELECT count(*) FROM course_result WHERE student_id=?", student.id())).isZero();
        long id = call(teacher, "PUT", path, grade(74), 200).asLong();
        assertHidden(term);
        assertThat(progress(term).path("pendingConfirmation").asInt()).isZero();
        assertThat(call(teacher, "POST", path + "/submit", grade(74), 200).asLong()).isEqualTo(id);
        assertHidden(term);
        assertThat(progress(term).path("pendingConfirmation").asInt()).isEqualTo(1);
        call(teacher, "PUT", path, grade(75), 409);
        call(admin, "POST", "/admin/results/" + id + "/return", Map.of("reason", "核对项目总评"), 200);
        var roster = call(teacher, "GET", "/teacher/results/sections/" + section + "/roster", null, 200).get(0);
        assertThat(roster.path("status").asText()).isEqualTo("RETURNED");
        assertThat(roster.path("reviewNote").asText()).isEqualTo("核对项目总评");
        assertHidden(term);
        assertThat(progress(term).path("pendingConfirmation").asInt()).isZero();
        assertThat(call(teacher, "POST", path + "/submit", grade(81), 200).asLong()).isEqualTo(id);
        call(admin, "POST", "/admin/results/" + id + "/confirm", Map.of("decision", Map.of("manualCategoryId", Long.MAX_VALUE, "manualRuleNote", "无效节点")), 400);
        assertThat(snapshot(id).path("status").asText()).isEqualTo("SUBMITTED");
        assertThat(snapshot(id).path("confirmed_at").isNull()).isTrue();
        assertThat(count("SELECT count(*) FROM activity WHERE subject_id=? AND action='CONFIRM_RESULT'", student.id())).isZero();
        call(admin, "POST", "/admin/results/" + id + "/confirm", Map.of(), 200);
        var confirmed = progress(term).path("confirmed");
        assertThat(confirmed.size()).isEqualTo(1);
        assertThat(confirmed.get(0).path("id").asLong()).isEqualTo(id);
        assertThat(confirmed.get(0).path("score").asInt()).isEqualTo(81);
        assertThat(progress(term).path("counts").path("completedCredits").asInt()).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM course_result WHERE student_id=? AND term_id=? AND course_id=?",
                student.id(), term, course)).isEqualTo(1);
        call(admin, "POST", "/admin/results/" + id + "/confirm", Map.of(), 409);
        call(admin, "POST", "/admin/results/" + id + "/return", Map.of("reason", "重复退回"), 409);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "SUBMITTED", "RETURNED"})
    void directRegistrationReusesTheTeacherAttempt(String state) throws Exception {
        long term = term(), course = course();
        bind(program(course, 2));
        long section = section(term, course, teacher, 3, List.of());
        publish(section);
        enroll(student, section);
        long id = call(teacher, "PUT", teacherPath(section), grade(74), 200).asLong();
        if (!state.equals("DRAFT")) call(teacher, "POST", teacherPath(section) + "/submit", grade(74), 200);
        if (state.equals("RETURNED")) call(admin, "POST", "/admin/results/" + id + "/return", Map.of("reason", "复核"), 200);
        assertThat(register(term, course, 88)).isEqualTo(id);
        assertThat(snapshot(id).path("section_id").asLong()).isEqualTo(section);
        assertThat(snapshot(id).path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(snapshot(id).path("score").asInt()).isEqualTo(88);
        assertThat(count("SELECT count(*) FROM course_result WHERE student_id=? AND term_id=? AND course_id=?",
                student.id(), term, course)).isEqualTo(1);
        call(admin, "POST", "/admin/results", registration(term, course, 89), 409);
        assertThat(progress(term).path("confirmed").size()).isEqualTo(1);
        var roster = call(teacher, "GET", "/teacher/results/sections/" + section + "/roster", null, 200);
        assertThat(roster.size()).isEqualTo(1);
        assertThat(roster.get(0).path("resultId").asLong()).isEqualTo(id);
        assertThat(roster.get(0).path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(roster.get(0).path("score").asInt()).isEqualTo(88);
    }

    @Test
    void unboundStudentCanReceiveGradeOnlyResultsWithoutASectionAndAuditRetainsTermAndOwner() throws Exception {
        long term = term(), otherTerm = term("2021-01-04"), course = course();
        long id = call(admin, "POST", "/admin/results", Map.of("studentId", student.id(), "termId", term,
                "courseId", course, "grade", Map.of("gradeLabel", "良好", "passed", true)), 200).asLong();
        var original = snapshot(id);
        assertThat(original.path("section_id").isNull()).isTrue();
        assertThat(original.path("score").isNull()).isTrue();
        var overview = progress(term);
        assertThat(overview.path("version").isNull()).isTrue();
        assertThat(overview.path("categories").size()).isZero();
        assertThat(overview.path("pendingRecognition").asInt()).isEqualTo(1);
        assertThat(overview.path("counts").path("completedCredits").asInt()).isZero();
        assertThat(overview.path("confirmed").get(0).path("contributionStatus").asText()).isEqualTo("UNMATCHED_RULE");
        var filters = Map.of("termId", term, "action", "REGISTER_RESULT");
        var activity = query(admin, "/activity", filters).path("entries");
        assertThat(activity.size()).isEqualTo(1);
        assertThat(activity.get(0).path("detail").asText()).contains(Long.toString(id));
        assertThat(activity.get(0).path("studentName").asText()).isEqualTo(student.username());
        assertThat(query(student, "/activity", filters).path("entries")).isEqualTo(activity);
        assertThat(query(student2, "/activity", filters).path("entries").size()).isZero();
        assertThat(query(admin, "/activity", Map.of("termId", otherTerm, "action", "REGISTER_RESULT"))
                .path("entries").size()).isZero();
        call(student, "GET", "/admin/results?termId=" + term, null, 403);
        call(admin, "POST", "/admin/results/" + id + "/correct", Map.of("grade",
                Map.of("gradeLabel", "优秀", "passed", true), "reason", "复核原始等级"), 200);
        var history = call(student, "GET", "/student/progress/results/" + id + "/history", null, 200).get(0);
        assertThat(history.path("beforeGrade").asText()).isEqualTo("良好");
        assertThat(history.path("afterGrade").asText()).isEqualTo("优秀");
        assertThat(history.path("beforeScore").isNull()).isTrue();
        assertThat(history.path("afterScore").isNull()).isTrue();
        assertThat(history.path("beforeVersion")).isEqualTo(history.path("afterVersion"));
        assertThat(history.path("beforeRule")).isEqualTo(history.path("afterRule"));
        call(student2, "GET", "/student/progress/results/" + id + "/history", null, 404);
    }

    @Test
    void rebindingAndCorrectionPreserveCatalogAndRecognitionSnapshots() throws Exception {
        long term = term(), course = course();
        long originalVersion = program(course, 2);
        bind(originalVersion);
        long id = register(term, course, 88);
        var original = snapshot(id);
        long revision = program(course, 3);
        assertThat(progress(term).path("version").path("id").asLong()).isEqualTo(originalVersion);
        call(admin, "PUT", "/admin/courses/" + course, Map.of("code", "REV-" + UUID.randomUUID(),
                "name", "修订课程名称", "credits", 3, "category", "选修", "department", "测试学院", "description", "修订目录"), 200);
        bind(revision);
        assertThat(snapshot(id)).isEqualTo(original);
        var rebound = progress(term);
        var reboundRow = rebound.path("confirmed").get(0);
        assertThat(reboundRow.path("snapshots").get(0).path("versionId").asLong()).isEqualTo(originalVersion);
        assertThat(reboundRow.path("snapshots").get(0).path("recognizedCredits").decimalValue()).isEqualByComparingTo("2");
        assertThat(rebound.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("3");
        assertThat(reboundRow.path("matchedCategories").get(0).path("categoryPath").asText()).contains("专业核心");
        call(admin, "POST", "/admin/results/" + id + "/correct", Map.of("grade", grade(90), "reason", "复核分数",
                "decision", Map.of("manualCategoryId", Long.MAX_VALUE, "manualRuleNote", "无效节点")), 400);
        assertThat(snapshot(id)).isEqualTo(original);
        assertThat(count("SELECT count(*) FROM result_correction WHERE result_id=?", id)).isZero();
        call(admin, "POST", "/admin/results/" + id + "/correct", Map.of("grade", grade(90), "reason", "复核原始分数"), 200);
        var corrected = snapshot(id);
        assertThat(corrected.path("score").asInt()).isEqualTo(90);
        for (String field : List.of("course_code", "course_name", "catalog_credits", "confirmed_by", "confirmed_at")) {
            assertThat(corrected.path(field)).as(field).isEqualTo(original.path(field));
        }
        assertThat(corrected.path("version_id").asLong()).isEqualTo(revision);
        assertThat(corrected.path("recognized_credits").decimalValue()).isEqualByComparingTo("3");
        var audit = db.sql("SELECT before_value::text,after_value::text,reason,corrected_by FROM result_correction WHERE result_id=?")
                .param(id).query().singleRow();
        assertThat(json.readTree((String) audit.get("before_value"))).isEqualTo(original);
        assertThat(json.readTree((String) audit.get("after_value"))).isEqualTo(corrected);
        assertThat(audit.get("corrected_by")).isEqualTo(admin.id());
        assertThat(audit.get("reason")).isEqualTo("复核原始分数");
        var history = call(student, "GET", "/student/progress/results/" + id + "/history", null, 200).get(0);
        assertThat(history.path("beforeScore").asInt()).isEqualTo(88);
        assertThat(history.path("afterScore").asInt()).isEqualTo(90);
        assertThat(history.path("beforeVersion").asText()).isNotEqualTo(history.path("afterVersion").asText());
        call(student2, "GET", "/student/progress/results/" + id + "/history", null, 404);
    }

    @Test
    void repeatAcrossTermsRemainsPendingRecognitionWithoutDoubleCountingCredits() throws Exception {
        long earlier = term("2020-01-06"), later = term("2021-01-04"), course = course();
        bind(program(course, 2));
        long first = register(earlier, course, 80);
        long repeat = register(later, course, 90);
        assertThat(repeat).isNotEqualTo(first);
        assertThat(progress(earlier).path("confirmed").size()).isEqualTo(1);
        var overview = progress(later);
        assertThat(overview.path("confirmed").valueStream().map(r -> r.path("contributionStatus").asText()).toList())
                .containsExactlyInAnyOrder("COUNTED", "REPEAT");
        assertThat(overview.path("counts").path("completedCredits").asInt()).isEqualTo(2);
        assertThat(overview.path("counts").path("completedCourses").asInt()).isEqualTo(1);
        assertThat(overview.path("pendingRecognition").asInt()).isZero();
        assertThat(overview.path("confirmed").valueStream()
                .filter(r -> r.path("id").asLong() == repeat).findFirst().orElseThrow()
                .path("totalCreditContribution").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void sameCourseCanBelongToSeveralCategoriesButNotTwiceInOneCategory() throws Exception {
        long course = course();
        var form = new HashMap<>(programForm(course, 2));
        var category = new HashMap<>(category(course, 2));
        category.put("children", List.of(category(course, 2)));
        form.put("categories", List.of(category));
        long shared = call(admin, "POST", "/admin/programs", form, 200).asLong();
        assertThat(count("SELECT count(*) FROM program_category WHERE version_id=?", shared)).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM program_pool WHERE version_id=?", shared)).isEqualTo(2);

        var duplicate = new HashMap<>(category(course, 2));
        duplicate.put("courses", List.of(pool(course, 2), pool(course, 2)));
        var invalid = new HashMap<>(programForm(course, 2));
        invalid.put("categories", List.of(duplicate));
        long categories = count("SELECT count(*) FROM program_category");
        long pool = count("SELECT count(*) FROM program_pool");
        long audit = count("SELECT count(*) FROM activity WHERE actor_id=? AND action='PUBLISH_PROGRAM'", admin.id());
        call(admin, "POST", "/admin/programs", invalid, 400);
        assertThat(count("SELECT count(*) FROM program_version WHERE code=?", invalid.get("code"))).isZero();
        assertThat(count("SELECT count(*) FROM program_category")).isEqualTo(categories);
        assertThat(count("SELECT count(*) FROM program_pool")).isEqualTo(pool);
        assertThat(count("SELECT count(*) FROM activity WHERE actor_id=? AND action='PUBLISH_PROGRAM'", admin.id()))
                .isEqualTo(audit);
    }

    private Map<String, Object> grade(int score) { return Map.of("score", score, "passed", true); }

    private String teacherPath(long section) {
        return "/teacher/results/sections/" + section + "/students/" + student.id();
    }

    private JsonNode progress(long term) throws Exception {
        return call(student, "GET", "/student/progress?termId=" + term, null, 200);
    }

    private void assertHidden(long term) throws Exception {
        var overview = progress(term);
        assertThat(overview.path("confirmed").size()).isZero();
        assertThat(overview.path("studying").size()).isEqualTo(1);
        for (var row : overview.path("studying")) {
            assertThat(row.has("score")).isFalse();
            assertThat(row.has("gradeLabel")).isFalse();
        }
    }

    private Map<String, Object> category(long course, int credits) {
        var c = new LinkedHashMap<String, Object>();
        c.put("name", "专业核心");
        c.put("minCredits", credits);
        c.put("minCourses", 1);
        c.put("notes", "");
        c.put("choiceMode", "ALL");
        c.put("minSubgroups", 0);
        c.put("requirementLevel", "GRADUATION");
        c.put("children", List.of());
        c.put("courses", List.of(pool(course, credits)));
        c.put("rules", List.of());
        return c;
    }

    private Map<String, Object> pool(long course, int credits) {
        var p = new LinkedHashMap<String, Object>();
        p.put("courseId", course);
        p.put("required", true);
        p.put("creditOverride", credits);
        p.put("countsTowardTotal", true);
        p.put("ruleNote", "按培养方案认定");
        return p;
    }

    private Map<String, Object> programForm(long course, int credits) {
        return Map.of("code", "IT-" + UUID.randomUUID(), "name", "测试培养方案", "major", "软件工程",
                "entryYear", 2024, "studyType", "本科", "minCredits", credits, "notes", "",
                "categories", List.of(category(course, credits)));
    }

    private long program(long course, int credits) throws Exception {
        return call(admin, "POST", "/admin/programs", programForm(course, credits), 200).asLong();
    }

    private void bind(long version) throws Exception {
        call(admin, "PUT", "/admin/programs/students/" + student.id(), Map.of("versionId", version), 200);
    }

    private Map<String, Object> registration(long term, long course, int score) {
        return Map.of("studentId", student.id(), "termId", term, "courseId", course, "grade", grade(score));
    }

    private long register(long term, long course, int score) throws Exception {
        return call(admin, "POST", "/admin/results", registration(term, course, score), 200).asLong();
    }

    private JsonNode snapshot(long id) {
        return json.readTree(db.sql("""
                SELECT (to_jsonb(r) || jsonb_build_object('snapshots',
                    coalesce((SELECT jsonb_agg(to_jsonb(s) ORDER BY s.id)
                              FROM result_recognition_snapshot s WHERE s.result_id=r.id), '[]'::jsonb)))::text
                FROM course_result r WHERE r.id=?
                """)
                .param(id).query(String.class).single());
    }
}
