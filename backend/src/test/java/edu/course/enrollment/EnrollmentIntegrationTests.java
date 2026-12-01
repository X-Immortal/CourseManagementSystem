package edu.course.enrollment;

import static org.assertj.core.api.Assertions.assertThat;

import edu.course.support.IntegrationSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

class EnrollmentIntegrationTests extends IntegrationSupport {
    @Autowired DataSource dataSource;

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
        var detail = call(student, "GET", "/student/sections/" + second, null, 200);
        assertThat(detail.path("check").path("schedule").get(0).path("weeks")).isEqualTo(json.valueToTree(List.of(2)));
        call(student, "PUT", "/student/enrollments/" + second, null, 409);
        assertThat(count("SELECT count(*) FROM enrollment WHERE section_id=?", second)).isZero();
        long meeting = count("SELECT id FROM meeting WHERE section_id=?", first);
        call(admin, "POST", "/admin/changes", Map.of("meetingId", meeting, "weeks", List.of(2),
                "kind", "CANCEL", "reason", "第 2 周停课"), 201);
        enroll(student, second);
        assertThat(count("SELECT count(*) FROM student_schedule_alerts(?,?) WHERE kind='CONFLICT'", student.id(), second)).isZero();
        assertThat(count("SELECT count(*) FROM enrollment WHERE student_id=? AND active", student.id())).isEqualTo(2);
    }
}
