package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;
import static edu.course.enrollment.EnrollmentRecords.ReasonKind.*;

import edu.course.academic.EnrollmentSource;
import edu.course.academic.SectionStatus;
import edu.course.academic.TimeKind;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

final class EnrollmentRules {
    private EnrollmentRules() {}

    static Check check(
            Section s,
            Student profile,
            List<Reference> official,
            List<ScheduleAlert> schedule,
            OffsetDateTime now) {
        return check(s, profile, official, schedule, List.of(), now);
    }

    static Check check(
            Section s,
            Student profile,
            List<Reference> official,
            List<ScheduleAlert> schedule,
            List<PriorStudy> priorStudies,
            OffsetDateTime now) {
        var add = new ArrayList<Reason>();
        var drop = new ArrayList<Reason>();
        var warnings = new ArrayList<Reason>();
        if (s.status() != SectionStatus.PUBLISHED) add.add(new Reason(NOT_OPEN, "本班选课已结束"));
        if (now.isBefore(s.opens())) add.add(new Reason(WINDOW_NOT_STARTED, "学期选课窗口尚未开放"));
        if (!now.isBefore(s.closes())) add.add(new Reason(WINDOW_ENDED, "学期选课窗口已结束"));
        drop.addAll(add);
        if (s.addDeadline() != null && !now.isBefore(s.addDeadline()))
            add.add(new Reason(ADD_DEADLINE, "已过本班补选期限"));
        if (s.dropDeadline() != null && !now.isBefore(s.dropDeadline()))
            drop.add(new Reason(DROP_DEADLINE, "已过本班退选期限"));
        if (s.requiredMajor() != null && !s.requiredMajor().equals(profile.major()))
            add.add(new Reason(MAJOR, "限" + s.requiredMajor() + "专业"));
        if (s.requiredYear() != null && !Objects.equals(s.requiredYear(), profile.entryYear()))
            add.add(new Reason(ENTRY_YEAR, "限 " + s.requiredYear() + " 级学生"));
        if (s.source() == EnrollmentSource.ASSIGNED) drop.add(new Reason(ASSIGNED, "指选课程不可自助退选"));
        if (s.source() == EnrollmentSource.REQUIRED) drop.add(new Reason(REQUIRED, "必选课程不可自助退选"));
        if (s.occupied() >= s.capacity() && s.source() == null) add.add(new Reason(FULL, "本班名额已满"));
        for (var ref : official) {
            if (ref.id() == s.id()) continue;
            if (ref.courseId() == s.courseId())
                add.add(new Reason(SAME_COURSE, "已选同课 " + ref.classCode() + " 班，换班请先退选原班"));
            if (ref.timeKind() != TimeKind.FIXED)
                warnings.add(new Reason(UNKNOWN_TIME, "正式课表中的「" + ref.name() + "」无固定时间，请自行核对"));
        }
        if (s.timeKind() != TimeKind.FIXED)
            warnings.add(new Reason(UNKNOWN_TIME, "本班无固定时间，无法自动校验上课冲突"));
        String passedTerms =
                priorStudies.stream()
                        .filter(PriorStudy::passed)
                        .map(PriorStudy::termName)
                        .distinct()
                        .collect(Collectors.joining("、"));
        if (!passedTerms.isEmpty())
            warnings.add(
                    new Reason(
                            PRIOR_PASSED,
                            "曾在 " + passedTerms + " 通过本课程，再次通过将按重复修读计入待认定"));
        if (schedule.stream().anyMatch(a -> a.kind() == ScheduleKind.CONFLICT))
            add.add(new Reason(CONFLICT, "与正式课表存在时间冲突"));
        return new Check(add, drop, warnings, schedule);
    }
}
