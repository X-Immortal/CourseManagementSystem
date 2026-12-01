package edu.course.enrollment;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

class EnrollmentIntegrationTests extends IntegrationSupport {
    @Autowired DataSource dataSource;

    @ParameterizedTest
    @CsvSource({"MAJOR,PUT", "ENTRY_YEAR,PUT", "ADD_DEADLINE,PUT", "DROP_DEADLINE,DELETE",
            "ASSIGNED,DELETE", "REQUIRED,DELETE", "WINDOW_NOT_STARTED,PUT", "WINDOW_NOT_STARTED,DELETE",
            "WINDOW_ENDED,PUT", "WINDOW_ENDED,DELETE"})
    void persistedRulesBlockMutationsWithoutChangingReceiptOrHistory(String reason, String method) throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 3, List.of());
        publish(section);
        if (method.equals("DELETE")) enroll(student, section);
        var rules = new HashMap<String, Object>(Map.of("capacity", 3));
        switch (reason) {
            case "MAJOR" -> rules.put("requiredMajor", "其他专业");
            case "ENTRY_YEAR" -> rules.put("requiredYear", 2025);
            case "ADD_DEADLINE" -> rules.put("addDeadline", "2020-01-01T00:00:00Z");
            case "DROP_DEADLINE" -> rules.put("dropDeadline", "2020-01-01T00:00:00Z");
            case "ASSIGNED", "REQUIRED" -> db.sql("UPDATE enrollment SET source=? WHERE student_id=? AND section_id=?")
                    .params(reason, student.id(), section).update();
            case "WINDOW_NOT_STARTED", "WINDOW_ENDED" -> call(admin, "PUT", "/admin/terms/" + term,
                    Map.of("name", "规则验证 " + UUID.randomUUID(), "weekCount", 18, "startsOn", "2020-01-06",
                            "enrollmentOpens", reason.equals("WINDOW_NOT_STARTED") ? "2098-01-01T00:00:00Z" : "2020-01-01T00:00:00Z",
                            "enrollmentCloses", reason.equals("WINDOW_ENDED") ? "2021-01-01T00:00:00Z" : "2099-01-01T00:00:00Z"), 200);
            default -> throw new IllegalArgumentException(reason);
        }
        call(admin, "PUT", "/admin/sections/" + section + "/rules", rules, 204);
        String path = "/student/enrollments/" + section;
        var receipt = call(student, "GET", path, null, 200);
        var history = query(student, "/student/enrollment-history", Map.of("termId", term));
        var detail = call(student, "GET", "/student/sections/" + section, null, 200);
        assertThat(detail.path("check").path(method.equals("PUT") ? "addBlocks" : "dropBlocks")
                .valueStream().map(r -> r.path("kind").asText()).toList()).containsExactly(reason);
        assertThat(call(student, method, path, null, 409).path("reasons").get(0).path("kind").asText()).isEqualTo(reason);
        assertThat(call(student, "GET", path, null, 200)).isEqualTo(receipt);
        assertThat(query(student, "/student/enrollment-history", Map.of("termId", term))).isEqualTo(history);
        assertThat(call(student, "GET", "/student/sections/" + section, null, 200).path("section").path("occupied"))
                .isEqualTo(detail.path("section").path("occupied"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"FLEXIBLE", "UNSCHEDULED"})
    void unknownTimeSelectionRoundTripsThroughReceiptsOfficialScheduleAndHistory(String kind) throws Exception {
        long term = term();
        var form = new HashMap<>(sectionForm(term, course(), teacher, 3, List.of()));
        form.put("timeKind", kind);
        long section = call(admin, "POST", "/admin/sections", form, 200).asLong();
        publish(section);
        assertThat(call(student, "GET", "/student/sections/" + section, null, 200)
                .path("check").path("warnings").get(0).path("kind").asText()).isEqualTo("UNKNOWN_TIME");
        assertReceipt(section, false);
        enroll(student, section);
        assertReceipt(section, true);
        var official = query(student, "/student/enrollments", Map.of("termId", term));
        assertThat(official.size()).isEqualTo(1);
        assertThat(official.get(0).path("section").path("id").asLong()).isEqualTo(section);
        assertThat(official.get(0).path("meetings").size()).isZero();
        var history = query(student, "/student/enrollment-history", Map.of("termId", term));
        enroll(student, section);
        assertThat(query(student, "/student/enrollment-history", Map.of("termId", term))).isEqualTo(history);
        call(student, "DELETE", "/student/enrollments/" + section, null, 204);
        assertReceipt(section, false);
        assertThat(query(student, "/student/enrollments", Map.of("termId", term)).size()).isZero();
        assertThat(query(student, "/student/enrollment-history", Map.of("termId", term))
                .valueStream().map(e -> e.path("action").asText()).toList()).containsExactly("DROP", "ENROLL");
        assertThat(query(student2, "/student/enrollment-history", Map.of("termId", term)).size()).isZero();
    }

    @Test
    void twoStudentsCompetingForLastSeatPreserveCapacityAndFailureHasNoAudit() throws Exception {
        long section = section(term(), course(), teacher, 1, List.of());
        publish(section);
        var responses = raceOnSection(section,
                () -> raw(student, "PUT", "/student/enrollments/" + section, null),
                () -> raw(student2, "PUT", "/student/enrollments/" + section, null));
        assertThat(responses).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(204, 409);
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=? AND active", section)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='ENROLL'", section)).isEqualTo(1);
        var loser = responses.get(0).getResponse().getStatus() == 409 ? student : student2;
        var winner = loser == student ? student2 : student;
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=? AND student_id=?", section, loser.id())).isZero();
        assertThat(body(responses.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow())
                .path("reasons").get(0).path("kind").asText()).isEqualTo("FULL");
        enroll(winner, section);
        call(admin, "PUT", "/admin/sections/" + section + "/rules", Map.of("capacity", 1), 204);
        var retry = race(
                () -> raw(winner, "DELETE", "/student/enrollments/" + section, null),
                () -> raw(loser, "PUT", "/student/enrollments/" + section, null));
        assertStatus(retry.get(0), 204);
        assertThat(retry.get(1).getResponse().getStatus()).isIn(204, 409);
        enroll(loser, section);
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=? AND active", section)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='DROP'", section)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='ENROLL'", section)).isEqualTo(2);
    }

    @Test
    void concurrentDuplicateAddAndDropAreIdempotent() throws Exception {
        long section = section(term(), course(), teacher, 1, List.of());
        publish(section);
        for (String method : List.of("PUT", "DELETE")) {
            var responses = raceOnSection(section,
                    () -> raw(student, method, "/student/enrollments/" + section, null),
                    () -> raw(student, method, "/student/enrollments/" + section, null));
            for (var response : responses) assertStatus(response, 204);
            assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=?", section)).isEqualTo(1);
            assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=? AND active", section))
                    .isEqualTo(method.equals("PUT") ? 1 : 0);
        }
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='ENROLL'", section)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM activity WHERE section_id=? AND action='DROP'", section)).isEqualTo(1);
    }

    @Test
    void concurrentSelectionOfTwoSectionsOfTheSameCourseKeepsOneEnrollment() throws Exception {
        long term = term(), course = course();
        long first = section(term, course, teacher, 2, List.of());
        long second = section(term, course, teacher2, 2, List.of());
        publish(first);
        publish(second);
        var responses = race(
                () -> raw(student, "PUT", "/student/enrollments/" + first, null),
                () -> raw(student, "PUT", "/student/enrollments/" + second, null));
        assertThat(responses).extracting(r -> r.getResponse().getStatus()).containsExactlyInAnyOrder(204, 409);
        var rejected = responses.stream().filter(r -> r.getResponse().getStatus() == 409).findFirst().orElseThrow();
        assertThat(body(rejected).path("reasons").get(0).path("kind").asText()).isEqualTo("SAME_COURSE");
        assertThat(count("SELECT count(*) FROM enrollment WHERE student_id=? AND active", student.id())).isEqualTo(1);
        long chosen = responses.get(0).getResponse().getStatus() == 204 ? first : second;
        long replacement = chosen == first ? second : first;
        call(student, "DELETE", "/student/enrollments/" + chosen, null, 204);
        enroll(student, replacement);
        assertReceipt(chosen, false);
        assertReceipt(replacement, true);
        assertThat(count("SELECT count(*) FROM enrollment WHERE student_id=? AND active", student.id())).isEqualTo(1);
        assertThat(query(student, "/student/enrollment-history", Map.of("termId", term))
                .valueStream().map(e -> e.path("action").asText()).toList()).containsExactly("ENROLL", "DROP", "ENROLL");
    }

    private void assertReceipt(long section, boolean active) throws Exception {
        var receipt = call(student, "GET", "/student/enrollments/" + section, null, 200);
        assertThat(receipt.path("sectionId").asLong()).isEqualTo(section);
        assertThat(receipt.path("active").asBoolean()).isEqualTo(active);
        if (active) assertThat(receipt.path("source").asText()).isEqualTo("SELF");
        else assertThat(receipt.path("source").isNull()).isTrue();
    }

    private <T> List<T> raceOnSection(long section, Callable<T> first, Callable<T> second) throws Exception {
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("SELECT id FROM section WHERE id=? FOR UPDATE")) {
                statement.setLong(1, section);
                statement.executeQuery().close();
            }
            return race(first, second, () -> {
                try {
                    long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
                    while (waitingTransactions() < 2 && System.nanoTime() < deadline) Thread.sleep(20);
                    assertThat(waitingTransactions()).as("Both requests must reach PostgreSQL row locks").isGreaterThanOrEqualTo(2);
                } finally {
                    connection.rollback();
                }
                return null;
            });
        }
    }

    private long waitingTransactions() {
        return count("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock'");
    }

    @Test
    void enrollmentWaitsForTermWriteLockBeforeCheckingRules() throws Exception {
        long term = term();
        long section = section(term, course(), teacher, 1, List.of());
        publish(section);
        try (var executor = Executors.newSingleThreadExecutor(); var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("SELECT id FROM term WHERE id=? FOR UPDATE")) {
                statement.setLong(1, term);
                statement.executeQuery().close();
            }
            var future = executor.submit(() -> raw(student, "PUT", "/student/enrollments/" + section, null));
            try {
                long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
                while (count("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock'") == 0
                        && System.nanoTime() < deadline) Thread.sleep(20);
                assertThat(count("SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock'"))
                        .isGreaterThanOrEqualTo(1);
                assertThat(future.isDone()).isFalse();
                try (var statement = connection.prepareStatement("UPDATE term SET enrollment_closes=now() WHERE id=?")) {
                    statement.setLong(1, term);
                    statement.executeUpdate();
                }
                connection.commit();
            } finally {
                connection.rollback();
            }
            var result = future.get(15, TimeUnit.SECONDS);
            assertStatus(result, 409);
            assertThat(body(result).path("reasons").get(0).path("kind").asText()).isEqualTo("WINDOW_ENDED");
            assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=?", section)).isZero();
        }
    }

    @Test
    void postgresScheduleFunctionBlocksOverlapOnlyOnEffectiveWeeks() throws Exception {
        long term = term();
        long first = section(term, course(), teacher, 3, List.of(meeting("A", 1, 2)));
        long second = section(term, course(), teacher2, 3, List.of(meeting("B", 2, 3)));
        publish(first);
        publish(second);
        enroll(student, first);
        db.sql("UPDATE enrollment SET source='ASSIGNED' WHERE student_id=? AND section_id=?")
                .params(student.id(), first).update();
        var detail = call(student, "GET", "/student/sections/" + second, null, 200);
        var alert = detail.path("check").path("schedule").get(0);
        assertThat(alert.path("weeks")).isEqualTo(json.valueToTree(List.of(2)));
        assertThat(alert.path("source").asText()).isEqualTo("ASSIGNED");
        assertThat(alert.path("sectionId").asLong()).isEqualTo(first);
        assertThat(alert.path("weekday").asInt()).isEqualTo(2);
        assertThat(alert.path("firstPeriod").asInt()).isEqualTo(3);
        assertThat(alert.path("lastPeriod").asInt()).isEqualTo(4);
        call(student, "PUT", "/student/enrollments/" + second, null, 409);
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=?", second)).isZero();
        long meeting = count("SELECT id FROM meeting WHERE section_id=?", first);
        call(admin, "POST", "/admin/changes", Map.of("meetingId", meeting, "weeks", List.of(2),
                "kind", "CANCEL", "reason", "第 2 周停课"), 201);
        assertThat(call(student, "GET", "/student/sections/" + first, null, 200)
                .path("meetings").get(0).path("weeks")).isEqualTo(json.valueToTree(List.of(1)));
        enroll(student, second);
        assertThat(count("SELECT count(*) FROM student_schedule_alerts(?,?) WHERE kind='CONFLICT'", student.id(), second)).isZero();
        assertThat(count("SELECT count(*) FROM enrollment WHERE student_id=? AND active", student.id())).isEqualTo(2);
    }
}
