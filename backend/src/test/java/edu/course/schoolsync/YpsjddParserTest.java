package edu.course.schoolsync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import java.util.List;

class YpsjddParserTest {

    @Test
    void parsesMultiSegmentSchedule() {
        var meetings = YpsjddParser.parse("周五 5-7节 1-18周 苏教B206, 周六 2-4节 1-18周 苏教B206");
        assertThat(meetings).hasSize(2);
        assertThat(meetings.get(0).weekday()).isEqualTo(5);
        assertThat(meetings.get(0).firstPeriod()).isEqualTo(5);
        assertThat(meetings.get(0).lastPeriod()).isEqualTo(7);
        assertThat(meetings.get(0).weeks()).hasSize(18);
        assertThat(meetings.get(0).room()).isEqualTo("苏教B206");
        assertThat(meetings.get(1).weekday()).isEqualTo(6);
        assertThat(meetings.get(1).firstPeriod()).isEqualTo(2);
        assertThat(meetings.get(1).lastPeriod()).isEqualTo(4);
    }

    @Test
    void parsesContinuationWeeksInheritingDayAndPeriods() {
        var meetings = YpsjddParser.parse("周三 7-8节 4-6周(双), 10周, 14周 费A-310");
        assertThat(meetings).hasSize(1);
        var m = meetings.get(0);
        assertThat(m.weekday()).isEqualTo(3);
        assertThat(m.firstPeriod()).isEqualTo(7);
        assertThat(m.lastPeriod()).isEqualTo(8);
        assertThat(m.weeks()).containsExactly(4, 6, 10, 14);
        assertThat(m.room()).isEqualTo("费A-310");
    }

    @Test
    void parsesLocalOddParityWithoutAffectingFollowingRanges() {
        var weeks = YpsjddParser.parseWeeksText("3-7周(单),10-12周");
        assertThat(weeks).containsExactly(3, 5, 7, 10, 11, 12);
    }

    @Test
    void treatsFreeTimeAndGarbageGracefullyWithoutThrowing() {
        assertThat(YpsjddParser.isFreeTime("自由时间 2-18周 自由地点")).isTrue();
        assertThat(YpsjddParser.parse("自由时间 2-18周 自由地点")).isEmpty();
        assertThat(YpsjddParser.parse("待定时间 地点待通知")).isEmpty();
        assertThat(YpsjddParser.parse(null)).isEmpty();
    }
}
