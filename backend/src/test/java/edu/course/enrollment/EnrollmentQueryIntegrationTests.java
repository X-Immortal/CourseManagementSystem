package edu.course.enrollment;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

class EnrollmentQueryIntegrationTests extends IntegrationSupport {
    @Test
    void searchCombinesFiltersAndPaginatesWithoutLosingTotalsOrRepeatingRows() throws Exception {
        long term = term();
        String code = "HCI-" + UUID.randomUUID();
        long course = call(admin, "POST", "/admin/courses", Map.of("code", code, "name", "人机交互系统",
                "credits", 2, "department", "软件学院", "category", "专业核心", "description", "课堂观察"), 200).asLong();
        var form = new HashMap<>(sectionForm(term, course, teacher, 3, List.of(meeting("A", 1))));
        form.put("campus", "鼓楼校区");
        long first = call(admin, "POST", "/admin/sections", form, 200).asLong();
        long otherCourse = call(admin, "POST", "/admin/courses", Map.of("code", "OTHER-" + UUID.randomUUID(),
                "name", "人机交互系统", "credits", 1, "department", "计算机学院", "category", "通识选修",
                "description", "另一门同名课程"), 200).asLong();
        long second = section(term, otherCourse, teacher2, 3, List.of());
        long third = section(term, course(), teacher2, 3, List.of());
        for (long id : List.of(first, second, third)) publish(id);

        assertThat(ids(search(term, Map.of("keyword", "人机交互系统")))).containsExactlyInAnyOrder(first, second);
        assertThat(ids(search(term, Map.of("keyword", code.toLowerCase(java.util.Locale.ROOT))))).containsExactly(first);
        assertThat(ids(search(term, Map.of("courseId", otherCourse)))).containsExactly(second);
        var filters = Map.<String, Object>of("name", "人机交互", "code", "hci", "campus", "鼓楼",
                "teacher", teacher.username(), "department", "软件学院", "category", "专业核心", "weekday", 2, "period", 3);
        assertThat(ids(search(term, filters))).containsExactly(first);
        for (String key : filters.keySet()) {
            var mismatch = new HashMap<>(filters);
            mismatch.put(key, key.equals("weekday") || key.equals("period") ? 7 : "不存在的值");
            assertThat(ids(search(term, mismatch))).as("Filter %s must participate in the query", key).isEmpty();
        }
        var all = search(term, Map.of());
        var page1 = search(term, Map.of("size", 1, "page", 1));
        var page2 = search(term, Map.of("size", 1, "page", 2));
        var page3 = search(term, Map.of("size", 1, "page", 3));
        for (var page : List.of(page1, page2, page3)) assertThat(page.path("total").asLong()).isEqualTo(3);
        assertThat(List.of(ids(page1).getFirst(), ids(page2).getFirst(), ids(page3).getFirst())).isEqualTo(ids(all));
        assertThat(ids(all)).containsExactlyInAnyOrder(first, second, third);
        var beyond = search(term, Map.of("size", 1, "page", 4));
        assertThat(ids(beyond)).isEmpty();
        assertThat(beyond.path("total").asLong()).isEqualTo(3);
    }

    @Test
    void availabilityFiltersUseEffectiveMeetingsAndKeepUnknownTimesAndCampusTransfers() throws Exception {
        long term = term();
        long official = section(term, course(), teacher, 3, List.of(meeting("A", 1, 2)));
        long conflict = section(term, course(), teacher2, 3, List.of(meeting("B", 2, 3)));
        long full = section(term, course(), teacher, 1, List.of());
        var unknownForm = new HashMap<>(sectionForm(term, course(), teacher, 3, List.of()));
        unknownForm.put("timeKind", "UNSCHEDULED");
        long unknown = call(admin, "POST", "/admin/sections", unknownForm, 200).asLong();
        var adjacentForm = new HashMap<>(sectionForm(term, course(), teacher2, 3,
                List.of(Map.of("weekday", 2, "firstPeriod", 5, "lastPeriod", 6, "weeks", List.of(2), "room", "C"))));
        adjacentForm.put("campus", "另一校区");
        long adjacent = call(admin, "POST", "/admin/sections", adjacentForm, 200).asLong();
        for (long id : List.of(official, conflict, full, unknown, adjacent)) publish(id);
        enroll(student, official);
        enroll(student2, full);

        assertThat(ids(search(term, Map.of("hideFull", true)))).contains(official, conflict, unknown, adjacent).doesNotContain(full);
        assertThat(ids(search(term, Map.of()))).contains(full);
        assertThat(ids(search(term, Map.of("hideConflict", true)))).contains(official, full, unknown, adjacent).doesNotContain(conflict);
        var detail = call(student, "GET", "/student/sections/" + adjacent, null, 200);
        var transfer = detail.path("check").path("schedule").get(0);
        assertThat(transfer.path("kind").asText()).isEqualTo("CAMPUS_TRANSFER");
        assertThat(transfer.path("sectionId").asLong()).isEqualTo(official);
        assertThat(transfer.path("weeks")).isEqualTo(json.valueToTree(List.of(2)));
        assertThat(detail.path("check").path("addBlocks").size()).isZero();
        enroll(student, adjacent);

        long meeting = count("SELECT id FROM meeting WHERE section_id=?", conflict);
        call(admin, "POST", "/admin/changes", Map.of("meetingId", meeting, "weeks", List.of(2, 3), "kind", "MOVE",
                "weekday", 4, "firstPeriod", 7, "lastPeriod", 8, "room", "B", "reason", "调整全部有效周次"), 201);
        long course = count("SELECT course_id FROM section WHERE id=?", conflict);
        assertThat(ids(search(term, Map.of("courseId", course, "weekday", 2)))).isEmpty();
        assertThat(ids(search(term, Map.of("courseId", course, "weekday", 4, "period", 8)))).containsExactly(conflict);
        assertThat(ids(search(term, Map.of("hideConflict", true)))).contains(conflict);
    }

    @Test
    void visibilityAndOfficialSchedulesRespectSectionStatusAndTerm() throws Exception {
        long earlier = term(), current = term("2021-01-04"), course = course();
        long historical = section(earlier, course, teacher, 3, List.of());
        long closed = section(current, course, teacher, 3, List.of());
        long draft = section(current, course(), teacher, 3, List.of());
        long cancelled = section(current, course(), teacher, 3, List.of());
        for (long id : List.of(historical, closed, cancelled)) publish(id);
        enroll(student, historical);
        enroll(student, closed);
        call(admin, "POST", "/admin/sections/" + closed + "/close", null, 204);
        call(admin, "POST", "/admin/sections/" + cancelled + "/cancel", Map.of("reason", "停开"), 204);
        assertThat(ids(search(current, Map.of()))).containsExactly(closed);
        assertThat(ids(search(earlier, Map.of()))).containsExactly(historical);
        for (long id : List.of(draft, cancelled)) call(student, "GET", "/student/sections/" + id, null, 404);
        assertThat(call(student, "GET", "/student/sections/" + closed, null, 200)
                .path("check").path("addBlocks").get(0).path("kind").asText()).isEqualTo("NOT_OPEN");
        var pastSchedule = query(student, "/student/enrollments", Map.of("termId", earlier));
        var currentSchedule = query(student, "/student/enrollments", Map.of("termId", current));
        assertThat(pastSchedule.valueStream().map(n -> n.path("section").path("id").asLong()).toList()).containsExactly(historical);
        assertThat(currentSchedule.valueStream().map(n -> n.path("section").path("id").asLong()).toList()).containsExactly(closed);
    }

    private JsonNode search(long term, Map<String, ?> filters) throws Exception {
        var parameters = new HashMap<String, Object>(filters);
        parameters.put("termId", term);
        return query(student, "/student/sections", parameters);
    }

    private List<Long> ids(JsonNode page) {
        return page.path("items").valueStream().map(n -> n.path("section").path("id").asLong()).toList();
    }
}
