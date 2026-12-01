package edu.course.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

class OfferingIntegrationTests extends IntegrationSupport {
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
