package edu.course.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class OfferingIntegrationTests extends IntegrationSupport {
    @Test
    void termsSortByDateThenIdAndCannotShrinkBelowScheduledWeeks() throws Exception {
        long term = term("2021-01-04");
        term("2021-01-04");
        term("2020-01-06");
        var terms = call(student, "GET", "/terms", null, 200).valueStream().toList();
        assertThat(terms).isSortedAccordingTo(Comparator.comparing((JsonNode n) -> n.path("startsOn").asText())
                .thenComparingLong(n -> n.path("id").asLong()).reversed());
        long section = section(term, course(), teacher, 3, List.of(meeting("A", 12, 14)));
        publish(section);
        var original = terms.stream().filter(t -> t.path("id").asLong() == term).findFirst().orElseThrow();
        var form = new HashMap<String, Object>();
        for (String field : List.of("name", "startsOn", "enrollmentOpens", "enrollmentCloses")) {
            form.put(field, original.path(field).asText());
        }
        form.put("weekCount", 13);
        call(admin, "PUT", "/admin/terms/" + term, form, 409);
        assertThat(count("SELECT week_count FROM term WHERE id=?", term)).isEqualTo(18);
        assertThat(count("SELECT count(*) FROM activity WHERE term_id=? AND action='UPDATE_TERM'", term)).isZero();
        form.put("weekCount", 14);
        call(admin, "PUT", "/admin/terms/" + term, form, 200);
        assertThat(count("SELECT week_count FROM term WHERE id=?", term)).isEqualTo(14);
    }

    @Test
    void concurrentTeachingContentAndCapacityEditsPreserveBothChanges() throws Exception {
        long section = section(term(), course(), teacher, 3, List.of());
        publish(section);
        var content = Map.of("syllabus", "课堂观察", "assessment", "项目评估", "calendar", "第 12 周研讨");
        var results = race(
                () -> raw(teacher, "PUT", "/teacher/sections/" + section + "/content", content),
                () -> raw(admin, "PUT", "/admin/sections/" + section + "/rules", Map.of("capacity", 4)));
        for (var result : results) assertStatus(result, 204);
        var saved = call(admin, "GET", "/admin/sections/" + section, null, 200).path("section");
        assertThat(saved.path("capacity").asInt()).isEqualTo(4);
        content.forEach((key, value) -> assertThat(saved.path(key).asText()).isEqualTo(value));
        assertThat(saved.path("contentUpdatedAt").isNull()).isFalse();
        call(teacher2, "PUT", "/teacher/sections/" + section + "/content", content, 403);
        assertThat(call(admin, "GET", "/admin/sections/" + section, null, 200).path("section")).isEqualTo(saved);
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='UPDATE_CONTENT'", section)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='UPDATE_SECTION'", section)).isEqualTo(1);
    }

    @Test
    void concurrentClosureAndCancellationEndCancelledWithEachEnrollmentWithdrawnOnce() throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 3, List.of());
        publish(section);
        enroll(student, section);
        enroll(student2, section);
        String path = "/admin/sections/" + section;
        var results = race(
                () -> raw(admin, "POST", path + "/close", null),
                () -> raw(admin, "POST", path + "/cancel", Map.of("reason", "合班停开")));
        assertThat(results.get(0).getResponse().getStatus()).isIn(204, 409);
        assertStatus(results.get(1), 204);
        assertThat(call(admin, "GET", path, null, 200).path("section").path("status").asText()).isEqualTo("CANCELLED");
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=? AND active", section)).isZero();
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='ADMIN_CANCEL_SECTION_DROP'", section)).isEqualTo(2);
        for (var who : List.of(student, student2)) {
            assertThat(call(who, "GET", "/student/enrollments/" + section, null, 200).path("active").asBoolean()).isFalse();
            assertThat(query(who, "/student/enrollment-history", Map.of("termId", term))
                    .valueStream().map(e -> e.path("action").asText()).toList()).containsExactly("ADMIN_CANCEL_SECTION_DROP", "ENROLL");
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void publicationChecksTeacherAndRoomConflictsOnOverlappingWeeks(boolean sameTeacher) throws Exception {
        long term = term();
        long existing = section(term, course(), teacher, 3, List.of(meeting("A", 1, 2)));
        publish(existing);
        long draft = section(term, course(), sameTeacher ? teacher : teacher2, 3,
                List.of(meeting(sameTeacher ? "B" : "A", 2, 3)));
        var preview = call(admin, "GET", "/admin/sections/" + draft + "/preview", null, 200);
        assertThat(preview.path("conflicts").size()).isEqualTo(1);
        var conflict = preview.path("conflicts").get(0);
        assertThat(conflict.path("week").asInt()).isEqualTo(2);
        assertThat(conflict.path("teacherConflict").asBoolean()).isEqualTo(sameTeacher);
        assertThat(conflict.path("roomConflict").asBoolean()).isEqualTo(!sameTeacher);
        call(admin, "POST", "/admin/sections/" + draft + "/publish", null, 409);
        assertThat(db.sql("SELECT status FROM section WHERE id=?").param(draft).query(String.class).single()).isEqualTo("DRAFT");
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='PUBLISH_SECTION'", draft)).isZero();
        long meeting = count("SELECT id FROM meeting WHERE section_id=?", existing);
        call(admin, "POST", "/admin/changes", Map.of("meetingId", meeting, "weeks", List.of(2),
                "kind", "CANCEL", "reason", "取消冲突周"), 201);
        publish(draft);
        assertThat(count("SELECT count(*) FROM effective_meeting WHERE section_id=?", draft)).isEqualTo(2);
    }

    @Test
    void draftPublicationClosureAndCancellationEnforceTransitionsAndWithdrawRoster() throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 2, List.of(meeting("A", 1)));
        String path = "/admin/sections/" + section;
        call(admin, "POST", path + "/close", null, 409);
        call(student, "PUT", "/student/enrollments/" + section, null, 404);
        publish(section);
        call(admin, "POST", path + "/publish", null, 409);
        enroll(student, section);
        enroll(student2, section);
        call(admin, "PUT", path + "/rules", Map.of("capacity", 1), 409);
        assertThat(count("SELECT capacity FROM section WHERE id=?", section)).isEqualTo(2);
        call(teacher2, "GET", "/teacher/sections/" + section + "/roster", null, 403);
        call(admin, "POST", path + "/close", null, 204);
        call(student, "DELETE", "/student/enrollments/" + section, null, 409);
        assertThat(count("SELECT count(*) FROM effective_meeting WHERE section_id=?", section)).isEqualTo(1);
        long overlapping = section(term, course(), teacher2, 2, List.of(meeting("A", 1)));
        call(admin, "POST", "/admin/sections/" + overlapping + "/publish", null, 409);
        call(admin, "POST", path + "/cancel", Map.of("reason", "合班停开"), 204);
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=? AND active", section)).isZero();
        assertThat(call(teacher, "GET", "/teacher/sections/" + section + "/roster", null, 200).size()).isZero();
        call(admin, "POST", path + "/cancel", Map.of("reason", "再次停开"), 409);
        call(admin, "POST", path + "/publish", null, 409);
        publish(overlapping);
    }

    @Test
    void invalidMeetingsAndFailedDraftEditsLeaveStoredMeetingsUnchanged() throws Exception {
        long term = term();
        long course = course();
        var form = new HashMap<>(sectionForm(term, course, teacher, 2, List.of(meeting("A", 3, 1, 3))));
        long section = call(admin, "POST", "/admin/sections", form, 200).asLong();
        var original = call(admin, "GET", "/admin/sections/" + section, null, 200).path("meetings");
        assertThat(original.get(0).path("weeks")).isEqualTo(json.valueToTree(List.of(1, 3)));
        for (var bad : List.of(
                Map.of("weekday", 0, "firstPeriod", 1, "lastPeriod", 2, "room", "A", "weeks", List.of(1)),
                Map.of("weekday", 2, "firstPeriod", 5, "lastPeriod", 4, "room", "A", "weeks", List.of(1)),
                meeting("A", 19), meeting("A", 0), meeting("A"))) {
            form.put("meetings", List.of(bad));
            call(admin, "PUT", "/admin/sections/" + section, form, 400);
            assertThat(call(admin, "GET", "/admin/sections/" + section, null, 200).path("meetings")).isEqualTo(original);
        }
        form.put("meetings", List.of(meeting("A", 1), meeting("B", 1)));
        call(admin, "PUT", "/admin/sections/" + section, form, 409);
        form.put("timeKind", "FLEXIBLE");
        call(admin, "PUT", "/admin/sections/" + section, form, 400);
        form.put("timeKind", "FIXED");
        form.put("meetings", List.of());
        call(admin, "PUT", "/admin/sections/" + section, form, 200);
        call(admin, "POST", "/admin/sections/" + section + "/publish", null, 409);
    }
}
