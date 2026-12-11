package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;
import static edu.course.enrollment.EnrollmentRecords.ReasonKind.*;
import static org.junit.jupiter.api.Assertions.*;

import edu.course.academic.EnrollmentSource;
import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;
import edu.course.results.ResultModels.Recognition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

class EnrollmentRulesTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T08:00:00Z");
    private final Fixture fixture = new Fixture();

    @Test
    void unrestrictedSectionAllowsAddAndDrop() {
        var check = fixture.check();
        assertTrue(check.addBlocks().isEmpty());
        assertTrue(check.dropBlocks().isEmpty());
        assertTrue(check.warnings().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = SectionStatus.class, names = {"DRAFT", "CLOSED", "CANCELLED"})
    void onlyPublishedSectionsAllowSelfService(SectionStatus status) {
        fixture.status = status;
        assertEquals(List.of(NOT_OPEN), kinds(fixture.check().addBlocks()));
        assertEquals(List.of(NOT_OPEN), kinds(fixture.check().dropBlocks()));
    }

    @ParameterizedTest
    @CsvSource({"-1, false", "0, false", "1, true"})
    void enrollmentOpensAtTheExactOpeningInstant(int offset, boolean blocked) {
        fixture.opens = NOW.plusNanos(offset);
        assertEquals(blocked, kinds(fixture.check().addBlocks()).contains(WINDOW_NOT_STARTED));
        assertEquals(blocked, kinds(fixture.check().dropBlocks()).contains(WINDOW_NOT_STARTED));
    }

    @ParameterizedTest
    @CsvSource({"-1, true", "0, true", "1, false"})
    void enrollmentClosesAtTheExactClosingInstant(int offset, boolean blocked) {
        fixture.closes = NOW.plusNanos(offset);
        assertEquals(blocked, kinds(fixture.check().addBlocks()).contains(WINDOW_ENDED));
        assertEquals(blocked, kinds(fixture.check().dropBlocks()).contains(WINDOW_ENDED));
    }

    @ParameterizedTest
    @CsvSource({"-1, true", "0, true", "1, false"})
    void addAndDropDeadlinesApplyIndependently(int offset, boolean blocked) {
        fixture.addDeadline = NOW.plusNanos(offset);
        assertEquals(blocked, kinds(fixture.check().addBlocks()).contains(ADD_DEADLINE));
        assertTrue(fixture.check().dropBlocks().isEmpty());
        fixture.addDeadline = null;
        fixture.dropDeadline = NOW.plusNanos(offset);
        assertEquals(blocked, kinds(fixture.check().dropBlocks()).contains(DROP_DEADLINE));
        assertTrue(fixture.check().addBlocks().isEmpty());
    }

    @Test
    void windowsCompareInstantsAcrossOffsets() {
        fixture.opens = NOW.withOffsetSameInstant(java.time.ZoneOffset.ofHours(8));
        assertTrue(fixture.check().addBlocks().isEmpty());
        fixture.closes = fixture.opens;
        assertEquals(List.of(WINDOW_ENDED), kinds(fixture.check().addBlocks()));
    }

    @Test
    void majorAndEntryYearRestrictionsOnlyBlockAdding() {
        fixture.major = "软件工程";
        fixture.year = 2024;
        assertTrue(fixture.check().addBlocks().isEmpty());
        fixture.profile = new Student("计算机科学", 2025);
        assertEquals(List.of(MAJOR, ENTRY_YEAR), kinds(fixture.check().addBlocks()));
        assertTrue(fixture.check().dropBlocks().isEmpty());
        fixture.profile = new Student(null, null);
        assertEquals(List.of(MAJOR, ENTRY_YEAR), kinds(fixture.check().addBlocks()));
    }

    @ParameterizedTest
    @CsvSource({"1, false", "2, true", "3, true"})
    void capacityIncludesTheLastSeatAndOverCapacity(int occupied, boolean full) {
        fixture.occupied = occupied;
        assertEquals(full, kinds(fixture.check().addBlocks()).contains(FULL));
        assertTrue(fixture.check().dropBlocks().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(EnrollmentSource.class)
    void existingEnrollmentDoesNotConsumeAnotherSeat(EnrollmentSource source) {
        fixture.occupied = fixture.capacity;
        fixture.source = source;
        assertTrue(fixture.check().addBlocks().isEmpty());
        assertEquals(source == EnrollmentSource.SELF ? List.of() : List.of(ReasonKind.valueOf(source.name())),
                kinds(fixture.check().dropBlocks()));
    }

    @Test
    void sameCourseInAnotherSectionBlocksAddingButOwnSectionIsIgnored() {
        fixture.references = List.of(new Reference(1, 10, "本班", "01", TimeKind.UNSCHEDULED));
        assertTrue(fixture.check().addBlocks().isEmpty());
        assertTrue(fixture.check().warnings().isEmpty());
        fixture.references = List.of(new Reference(2, 10, "同课", "02", TimeKind.FIXED));
        assertEquals(List.of(SAME_COURSE), kinds(fixture.check().addBlocks()));
        assertTrue(fixture.check().dropBlocks().isEmpty());
        fixture.references = List.of(new Reference(2, 11, "另一课", "02", TimeKind.FIXED));
        assertTrue(fixture.check().addBlocks().isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = TimeKind.class, names = {"FLEXIBLE", "UNSCHEDULED"})
    void unknownTimeProducesWarningsWithoutBlocking(TimeKind timeKind) {
        fixture.timeKind = timeKind;
        fixture.references = List.of(new Reference(2, 11, "另一课", "02", timeKind));
        assertEquals(List.of(UNKNOWN_TIME, UNKNOWN_TIME), kinds(fixture.check().warnings()));
        assertTrue(fixture.check().addBlocks().isEmpty());
        assertTrue(fixture.check().dropBlocks().isEmpty());
    }

    @Test
    void scheduleConflictsBlockOnceAndCampusTransfersRemainAdvisory() {
        var transfer = alert(ScheduleKind.CAMPUS_TRANSFER);
        fixture.schedule = List.of(transfer);
        assertTrue(fixture.check().addBlocks().isEmpty());
        fixture.schedule = List.of(transfer, alert(ScheduleKind.CONFLICT), alert(ScheduleKind.CONFLICT));
        var check = fixture.check();
        assertEquals(List.of(CONFLICT), kinds(check.addBlocks()));
        assertTrue(check.dropBlocks().isEmpty());
        assertEquals(fixture.schedule, check.schedule());
    }

    @Test
    void priorPassedStudyAddsWarningWithoutBlockingWhileFailedDoesNotWarn() {
        fixture.priorStudies = List.of(new PriorStudy(1, "2025—2026 春季学期", false, Recognition.FAILED));
        var failedCheck = fixture.check();
        assertTrue(failedCheck.addBlocks().isEmpty());
        assertTrue(failedCheck.dropBlocks().isEmpty());
        assertTrue(failedCheck.warnings().isEmpty());

        fixture.priorStudies = List.of(
                new PriorStudy(2, "2026—2027 秋季学期", true, Recognition.REPEAT),
                new PriorStudy(1, "2025—2026 春季学期", true, Recognition.COUNTED));
        var passedCheck = fixture.check();
        assertTrue(passedCheck.addBlocks().isEmpty());
        assertTrue(passedCheck.dropBlocks().isEmpty());
        assertEquals(List.of(PRIOR_PASSED), kinds(passedCheck.warnings()));
        assertTrue(passedCheck.warnings().getFirst().message().contains("2026—2027 秋季学期、2025—2026 春季学期"));
    }

    @Test
    void independentBlocksAreRetainedTogether() {
        fixture.status = SectionStatus.CLOSED;
        fixture.closes = NOW;
        fixture.addDeadline = NOW;
        fixture.dropDeadline = NOW;
        fixture.major = "其他专业";
        fixture.year = 2025;
        fixture.occupied = fixture.capacity;
        fixture.references = List.of(new Reference(2, 10, "同课", "02", TimeKind.FIXED));
        fixture.schedule = List.of(alert(ScheduleKind.CONFLICT));
        assertEquals(List.of(NOT_OPEN, WINDOW_ENDED, ADD_DEADLINE, MAJOR, ENTRY_YEAR, FULL, SAME_COURSE, CONFLICT),
                kinds(fixture.check().addBlocks()));
        assertEquals(List.of(NOT_OPEN, WINDOW_ENDED, DROP_DEADLINE), kinds(fixture.check().dropBlocks()));
    }

    private static List<ReasonKind> kinds(List<Reason> reasons) {
        return reasons.stream().map(Reason::kind).toList();
    }

    private static ScheduleAlert alert(ScheduleKind kind) {
        return new ScheduleAlert(kind, 2, "另一课", "02", EnrollmentSource.SELF, "其他校区",
                2, 3, 4, List.of(1, 3));
    }

    private static final class Fixture {
        SectionStatus status = SectionStatus.PUBLISHED;
        TimeKind timeKind = TimeKind.FIXED;
        EnrollmentSource source;
        int capacity = 2, occupied = 1;
        String major;
        Integer year;
        OffsetDateTime opens = NOW.minusDays(1), closes = NOW.plusDays(1), addDeadline, dropDeadline;
        Student profile = new Student("软件工程", 2024);
        List<Reference> references = List.of();
        List<ScheduleAlert> schedule = List.of();
        List<PriorStudy> priorStudies = List.of();

        Check check() {
            var section = new Section(1, 1, 10, "C10", "测试课程", BigDecimal.ONE, "学院", "选修", "",
                    "教师", "01", "校区", capacity, occupied, major, year, opens, closes, addDeadline,
                    dropDeadline, timeKind, status, source, "", "", "", null);
            return EnrollmentRules.check(section, profile, references, schedule, priorStudies, NOW);
        }
    }
}
