package edu.course.changes;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

class ChangeIntegrationTests extends IntegrationSupport {
    @Test
    void approvalRejectsAConflictIntroducedAfterSubmissionWithoutPublishingOrNotifying() throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 2, List.of(meeting("A", 1)));
        publish(section);
        enroll(student, section);
        long meeting = count("SELECT id FROM meeting WHERE section_id=?", section);
        long pending = call(teacher, "POST", "/teacher/changes", Map.of("meetingId", meeting,
                "weeks", List.of(1), "kind", "ROOM", "room", "B", "reason", "申请换教室"), 201).asLong();
        long occupied = section(term, course(), teacher2, 2, List.of(meeting("B", 1)));
        publish(occupied);
        call(admin, "POST", "/admin/changes/" + pending + "/decision", Map.of("approve", true), 409);
        assertThat(db.sql("SELECT status FROM teaching_change WHERE id=?").param(pending).query(String.class).single()).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM change_notice WHERE change_id=?", pending)).isZero();
        assertThat(count("SELECT count(*) FROM teaching_change WHERE id=? AND publication_order IS NOT NULL", pending)).isZero();
        assertThat(db.sql("SELECT room FROM effective_meeting WHERE section_id=?").param(section).query(String.class).single()).isEqualTo("A");
    }

    @Test
    void approvalAppliesOnlySelectedWeeksAndFreezesNoticeRecipients() throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 3, List.of(meeting("A", 12, 13, 14)));
        publish(section);
        enroll(student, section);
        long meeting = count("SELECT id FROM meeting WHERE section_id=?", section);
        var cancel = Map.of("meetingId", meeting, "weeks", List.of(12), "kind", "CANCEL", "reason", "第 12 周停课");
        call(teacher2, "POST", "/teacher/changes", cancel, 403);
        long cancelId = call(teacher, "POST", "/teacher/changes", cancel, 201).asLong();
        assertThat(count("SELECT count(*) FROM effective_meeting WHERE section_id=?", section)).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM change_notice WHERE change_id=?", cancelId)).isZero();
        call(admin, "POST", "/admin/changes/" + cancelId + "/decision", Map.of("approve", true), 204);
        assertThat(count("SELECT count(*) FROM effective_meeting WHERE section_id=? AND week=12", section)).isZero();
        long moveId = call(teacher, "POST", "/teacher/changes", Map.of("meetingId", meeting, "weeks", List.of(13),
                "kind", "MOVE", "weekday", 4, "firstPeriod", 7, "lastPeriod", 8, "room", "B", "reason", "第 13 周调课"), 201).asLong();
        assertThat(count("SELECT weekday FROM effective_meeting WHERE section_id=? AND week=13", section)).isEqualTo(2);
        call(admin, "POST", "/admin/changes/" + moveId + "/decision", Map.of("approve", true), 204);
        var slots = db.sql("SELECT week,weekday,first_period,last_period,room FROM effective_meeting WHERE section_id=? ORDER BY week")
                .param(section).query().listOfRows();
        assertThat(slots).containsExactly(
                Map.of("week", 13, "weekday", 4, "first_period", 7, "last_period", 8, "room", "B"),
                Map.of("week", 14, "weekday", 2, "first_period", 3, "last_period", 4, "room", "A"));
        assertThat(call(teacher, "GET", "/teacher/sections/" + section, null, 200).path("effective").size()).isEqualTo(2);
        assertThat(db.sql("SELECT student_id FROM change_notice WHERE change_id=?").param(moveId).query(Long.class).list())
                .containsExactly(student.id());
        enroll(student2, section);
        assertThat(call(student2, "GET", "/student/notices?termId=" + term, null, 200).size()).isZero();
        call(student2, "PUT", "/student/notices/" + moveId + "/read", null, 404);
        call(student, "DELETE", "/student/enrollments/" + section, null, 204);
        var notices = call(student, "GET", "/student/notices?termId=" + term, null, 200);
        assertThat(notices.size()).isEqualTo(2);
        var notice = notices.valueStream().filter(n -> n.path("id").asLong() == moveId).findFirst().orElseThrow();
        assertThat(notice.path("room").asText()).isEqualTo("A");
        assertThat(notice.path("newRoom").asText()).isEqualTo("B");
        assertThat(notice.path("weeks")).isEqualTo(json.valueToTree(List.of(13)));
        assertThat(notice.path("unread").asBoolean()).isTrue();
        call(student, "PUT", "/student/notices/" + moveId + "/read", null, 204);
        assertThat(count("SELECT count(*) FROM change_notice WHERE change_id=? AND read_at IS NOT NULL", moveId)).isEqualTo(1);
        call(admin, "POST", "/admin/changes/" + moveId + "/decision", Map.of("approve", true), 409);
    }

    @Test
    void approvalRechecksCurrentArrangementAndRollsBackStaleRequest() throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 2, List.of(meeting("A", 1, 2)));
        publish(section);
        enroll(student, section);
        long meeting = count("SELECT id FROM meeting WHERE section_id=?", section);
        var request = Map.of("meetingId", meeting, "weeks", List.of(1), "kind", "ROOM", "room", "B", "reason", "换教室");
        long pending = call(teacher, "POST", "/teacher/changes", request, 201).asLong();
        call(admin, "POST", "/admin/changes", Map.of("meetingId", meeting, "weeks", List.of(1),
                "kind", "ROOM", "room", "C", "reason", "另行安排"), 201);
        call(admin, "POST", "/admin/changes/" + pending + "/decision", Map.of("approve", true), 409);
        assertThat(db.sql("SELECT status FROM teaching_change WHERE id=?").param(pending).query(String.class).single()).isEqualTo("PENDING");
        assertThat(count("SELECT count(*) FROM change_notice WHERE change_id=?", pending)).isZero();
        assertThat(count("SELECT count(*) FROM teaching_change WHERE id=? AND publication_order IS NOT NULL", pending)).isZero();
        call(admin, "POST", "/admin/changes/" + pending + "/decision", Map.of("approve", false, "note", "已另行安排"), 204);
        assertThat(db.sql("SELECT status FROM teaching_change WHERE id=?").param(pending).query(String.class).single()).isEqualTo("REJECTED");
        assertThat(db.sql("SELECT room FROM effective_meeting WHERE section_id=? AND week=1").param(section).query(String.class).single()).isEqualTo("C");
    }
}
