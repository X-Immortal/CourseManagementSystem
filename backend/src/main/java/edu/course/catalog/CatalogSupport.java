package edu.course.catalog;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class CatalogSupport {
    private static final String[] WEEKDAY_LABELS = {"", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    private final MeetingMapper meetings;
    private final ActivityMapper activities;

    CatalogSupport(MeetingMapper meetings, ActivityMapper activities) {
        this.meetings = meetings;
        this.activities = activities;
    }

    static long currentUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "未获取到登录身份");
        }
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "无效的登录身份标识");
        }
    }

    static String normalizeBlankToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static String safeTrim(String value) {
        return value == null ? "" : value.trim();
    }

    static List<Integer> normalizeWeeks(List<Integer> rawWeeks, int maxWeek) {
        if (rawWeeks == null || rawWeeks.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "上课周次不能为空");
        }
        TreeSet<Integer> sorted = new TreeSet<>();
        for (Integer w : rawWeeks) {
            if (w == null || w < 1 || w > maxWeek) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "上课周次须在 1 到 " + maxWeek + " 周之间"
                );
            }
            sorted.add(w);
        }
        return List.copyOf(sorted);
    }

    static String formatWeekday(int weekday) {
        if (weekday >= 1 && weekday <= 7) {
            return WEEKDAY_LABELS[weekday];
        }
        return "周" + weekday;
    }

    static String formatWeeks(List<Integer> weeks) {
        if (weeks == null || weeks.isEmpty()) {
            return "未设周次";
        }
        List<Integer> sorted = new ArrayList<>(new TreeSet<>(weeks));
        if (sorted.size() == 1) {
            return "第" + sorted.getFirst() + "周";
        }
        boolean allOdd = sorted.stream().allMatch(w -> w % 2 == 1);
        boolean allEven = sorted.stream().allMatch(w -> w % 2 == 0);
        if ((allOdd || allEven) && isArithmeticProgression(sorted, 2) && sorted.size() >= 3) {
            return "第" + sorted.getFirst() + "-" + sorted.getLast() + "周" + (allOdd ? "（单周）" : "（双周）");
        }
        List<String> ranges = new ArrayList<>();
        int start = sorted.getFirst();
        int prev = start;
        for (int i = 1; i < sorted.size(); i++) {
            int curr = sorted.get(i);
            if (curr == prev + 1) {
                prev = curr;
            } else {
                ranges.add(start == prev ? String.valueOf(start) : start + "-" + prev);
                start = curr;
                prev = curr;
            }
        }
        ranges.add(start == prev ? String.valueOf(start) : start + "-" + prev);
        return "第" + String.join("、", ranges) + "周";
    }

    private static boolean isArithmeticProgression(List<Integer> list, int step) {
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i) - list.get(i - 1) != step) {
                return false;
            }
        }
        return true;
    }

    static String formatMeeting(int weekday, int firstPeriod, int lastPeriod, List<Integer> weeks, String room) {
        String periodText = firstPeriod == lastPeriod
                ? "第" + firstPeriod + "节"
                : "第" + firstPeriod + "-" + lastPeriod + "节";
        return formatWeekday(weekday) + " " + periodText + " · " + formatWeeks(weeks) + " · " + safeTrim(room);
    }

    static String formatInstant(Instant instant) {
        return instant == null ? "未设" : DISPLAY_TIME.format(instant);
    }

    static String timeKindLabel(CatalogEnums.TimeKind kind) {
        return switch (kind) {
            case FIXED -> "固定时段";
            case FLEXIBLE -> "自由时间";
            case UNSCHEDULED -> "时间待确认";
        };
    }

    static String roundStatus(Term term, Instant now) {
        if (now.isBefore(term.enrollmentOpens)) {
            return "UPCOMING";
        }
        if (now.isAfter(term.enrollmentCloses)) {
            return "CLOSED";
        }
        return "OPEN";
    }

    List<CatalogDtos.SectionItem> enrichSections(List<SectionMapper.SectionRow> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Long> ids = rows.stream().map(r -> r.id).toList();
        Map<Long, List<CatalogDtos.MeetingDto>> baseMap = new LinkedHashMap<>();
        for (Meeting m : meetings.selectBySectionIds(ids)) {
            List<Integer> weeks = m.weeks == null ? List.of() : m.weeks;
            baseMap.computeIfAbsent(m.sectionId, k -> new ArrayList<>())
                    .add(new CatalogDtos.MeetingDto(
                            m.id,
                            m.weekday,
                            m.firstPeriod,
                            m.lastPeriod,
                            weeks,
                            m.room,
                            formatMeeting(m.weekday, m.firstPeriod, m.lastPeriod, weeks, m.room)
                    ));
        }

        Map<Long, List<CatalogDtos.EffectiveMeetingSummary>> effectiveMap = new LinkedHashMap<>();
        for (MeetingMapper.EffectiveMeetingRow em : meetings.selectEffectiveBySectionIds(ids)) {
            List<Integer> weeks = em.weeks == null ? List.of() : em.weeks;
            effectiveMap.computeIfAbsent(em.sectionId, k -> new ArrayList<>())
                    .add(new CatalogDtos.EffectiveMeetingSummary(
                            em.meetingId,
                            em.weekday,
                            em.firstPeriod,
                            em.lastPeriod,
                            weeks,
                            em.room,
                            em.adjusted,
                            formatMeeting(em.weekday, em.firstPeriod, em.lastPeriod, weeks, em.room)
                                    + (em.adjusted ? "（含已发布变更）" : "")
                    ));
        }

        List<CatalogDtos.SectionItem> result = new ArrayList<>(rows.size());
        for (SectionMapper.SectionRow r : rows) {
            String assessment = r.assessment == null ? "" : r.assessment;
            result.add(new CatalogDtos.SectionItem(
                    r.id,
                    r.courseId,
                    r.courseCode,
                    r.courseName,
                    r.credits,
                    r.department,
                    r.category,
                    r.courseDescription == null ? "" : r.courseDescription,
                    r.termId,
                    r.termName,
                    r.teacherId,
                    r.teacherUsername,
                    r.teacherName,
                    r.classCode,
                    r.campus,
                    r.capacity,
                    r.enrolledCount,
                    r.requiredMajor,
                    r.requiredYear,
                    r.addDeadline,
                    r.dropDeadline,
                    r.timeKind,
                    r.status,
                    r.syllabus == null ? "" : r.syllabus,
                    assessment,
                    assessment.isBlank(),
                    r.calendar == null ? "" : r.calendar,
                    r.contentUpdatedAt,
                    Collections.unmodifiableList(baseMap.getOrDefault(r.id, List.of())),
                    Collections.unmodifiableList(effectiveMap.getOrDefault(r.id, List.of()))
            ));
        }
        return result;
    }

    void recordActivity(long actorId, String action, Long sectionId, Long subjectId, String detail) {
        ActivityRecord record = new ActivityRecord();
        record.actorId = actorId;
        record.action = action;
        record.sectionId = sectionId;
        record.subjectId = subjectId;
        record.detail = detail;
        record.occurredAt = Instant.now();
        activities.insert(record);
    }
}
