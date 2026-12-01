package edu.course.progress;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class ProgressIntegrationTests extends IntegrationSupport {
    @Test
    void initializedDemoProgressRetainsCrossTermRecognitionAndRequiredCourseGap() throws Exception {
        var demo = login("student", "student");
        var other = login("student", "student2");
        var spring = query(demo, "/student/progress", Map.of("termId", 1));
        var autumn = query(demo, "/student/progress", Map.of("termId", 2));
        assertThat(autumn.path("version").path("code").asText()).isEqualTo("SE-2024-V1");
        assertThat(query(other, "/student/progress", Map.of("termId", 2)).path("version").isNull()).isTrue();
        for (var overview : List.of(spring, autumn)) {
            assertThat(overview.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("1");
        }
        assertThat(autumn.path("pendingRecognition").asInt()).isEqualTo(1);
        assertThat(autumn.path("pendingConfirmation").asInt()).isEqualTo(1);
        assertThat(autumn.path("confirmed").valueStream().map(r -> r.path("recognition").asText()).toList())
                .containsExactlyInAnyOrder("COUNTED", "REPEAT");
        var pe = spring.path("confirmed").get(0);
        assertThat(pe.path("courseCode").asText()).isEqualTo("PE105");
        assertThat(pe.path("catalogCredits").decimalValue()).isEqualByComparingTo("0.75");
        assertThat(pe.path("recognizedCredits").decimalValue()).isEqualByComparingTo("1");
        assertThat(category(autumn, "专业核心").path("missingRequired").valueStream()
                .map(c -> c.path("courseId").asLong()).toList()).containsExactly(1L);
        for (var row : autumn.path("studying")) {
            assertThat(row.has("score")).isFalse();
            assertThat(row.has("gradeLabel")).isFalse();
        }
    }

    @Test
    void nestedProgramProgressAndGapSearchUseRecognizedCreditsAndTheSelectedTermCutoff() throws Exception {
        long earlier = term(), current = term("2021-01-04"), later = term("2022-01-03");
        long completedCourse = call(admin, "POST", "/admin/courses", Map.of("code", "PE-" + UUID.randomUUID(),
                "name", "体育与健康", "credits", new BigDecimal("0.75"), "department", "体育学院",
                "category", "公共必修", "description", "体育实践"), 200).asLong();
        long requiredCourse = course();
        var form = Map.of("code", "IT-" + UUID.randomUUID(), "name", "嵌套培养方案", "major", "软件工程",
                "entryYear", 2024, "studyType", "本科", "minCredits", 4, "notes", "",
                "categories", List.of(Map.of("name", "毕业要求", "minCredits", 4, "minCourses", 2, "notes", "",
                        "courses", List.of(), "children", List.of(
                                category("公共必修", completedCourse, 1), category("专业核心", requiredCourse, 3)))));
        long version = call(admin, "POST", "/admin/programs", form, 200).asLong();
        call(admin, "POST", "/admin/programs", form, 409);
        assertThat(count("SELECT count(*) FROM program_category WHERE version_id=?", version)).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM program_pool WHERE version_id=?", version)).isEqualTo(2);
        call(admin, "PUT", "/admin/programs/students/" + student.id(), Map.of("versionId", version), 200);
        long completed = register(earlier, completedCourse);
        long requiredSection = section(current, requiredCourse, teacher, 3, List.of());
        long completedSection = section(current, completedCourse, teacher, 3, List.of());
        publish(requiredSection);
        publish(completedSection);
        enroll(student, requiredSection);
        call(teacher, "POST", "/teacher/results/sections/" + requiredSection + "/students/" + student.id() + "/submit",
                Map.of("score", 85, "passed", true), 200);

        var overview = overview(current);
        assertThat(overview.path("version").path("id").asLong()).isEqualTo(version);
        assertThat(overview.path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("1");
        assertThat(overview(earlier).path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("1");
        assertThat(overview.path("counts").path("remainingCredits").decimalValue()).isEqualByComparingTo("3");
        assertThat(overview.path("pendingConfirmation").asInt()).isEqualTo(1);
        assertThat(overview.path("pendingRecognition").asInt()).isZero();
        assertThat(overview.path("confirmed").get(0).path("id").asLong()).isEqualTo(completed);
        assertThat(overview.path("confirmed").get(0).path("catalogCredits").decimalValue()).isEqualByComparingTo("0.75");
        assertThat(overview.path("confirmed").get(0).path("recognizedCredits").decimalValue()).isEqualByComparingTo("1");
        var root = category(overview, "毕业要求");
        var core = category(overview, "专业核心");
        long coreId = core.path("id").asLong();
        long rootId = root.path("id").asLong();
        assertThat(root.path("poolCourses").asInt()).isEqualTo(2);
        assertThat(root.path("poolCredits").decimalValue()).isEqualByComparingTo("4");
        assertThat(root.path("counts").path("studyingCredits").decimalValue()).isEqualByComparingTo("3");
        assertThat(overview.path("counts").path("studyingCredits").decimalValue()).isEqualByComparingTo("2");
        assertThat(root.path("counts").path("remainingCourses").asInt()).isEqualTo(1);
        assertThat(core.path("parentId").asLong()).isEqualTo(rootId);
        for (var category : List.of(root, core)) {
            assertThat(category.path("missingRequired").valueStream().map(c -> c.path("courseId").asLong()).toList())
                    .containsExactly(requiredCourse);
        }
        assertThat(gaps(current)).containsExactlyInAnyOrder(rootId, coreId);
        assertThat(candidates(current, rootId)).containsExactly(requiredSection);
        assertThat(candidates(current, coreId)).containsExactly(requiredSection);
        assertThat(candidates(current, Long.MAX_VALUE)).isEmpty();
        assertThat(query(student2, "/student/enrollment-gaps", Map.of("termId", current)).size()).isZero();
        assertThat(query(student2, "/student/sections", Map.of("termId", current, "categoryId", rootId))
                .path("items").size()).isZero();

        register(later, requiredCourse);
        assertThat(gaps(current)).containsExactlyInAnyOrder(rootId, coreId);
        assertThat(candidates(current, rootId)).containsExactly(requiredSection);
        assertThat(overview(current).path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("1");
        assertThat(overview(later).path("counts").path("completedCredits").decimalValue()).isEqualByComparingTo("4");
        assertThat(overview(later).path("counts").path("remainingCourses").asInt()).isZero();
        assertThat(gaps(later)).isEmpty();
    }

    private Map<String, Object> category(String name, long course, int credits) {
        return Map.of("name", name, "minCredits", credits, "minCourses", 1, "notes", "", "children", List.of(),
                "courses", List.of(Map.of("courseId", course, "required", true, "credits", credits, "ruleNote", "按方案认定")));
    }

    private long register(long term, long course) throws Exception {
        return call(admin, "POST", "/admin/results", Map.of("studentId", student.id(), "termId", term,
                "courseId", course, "grade", Map.of("gradeLabel", "良好", "passed", true)), 200).asLong();
    }

    private JsonNode overview(long term) throws Exception {
        return query(student, "/student/progress", Map.of("termId", term));
    }

    private JsonNode category(JsonNode overview, String name) {
        return overview.path("categories").valueStream().filter(c -> c.path("name").asText().equals(name)).findFirst().orElseThrow();
    }

    private List<Long> gaps(long term) throws Exception {
        return query(student, "/student/enrollment-gaps", Map.of("termId", term))
                .valueStream().map(g -> g.path("id").asLong()).toList();
    }

    private List<Long> candidates(long term, long category) throws Exception {
        return query(student, "/student/sections", Map.of("termId", term, "categoryId", category))
                .path("items").valueStream().map(i -> i.path("section").path("id").asLong()).toList();
    }
}
