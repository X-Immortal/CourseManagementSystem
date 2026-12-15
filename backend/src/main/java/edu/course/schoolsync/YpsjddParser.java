package edu.course.schoolsync;

import edu.course.schoolsync.SchoolSyncModels.ParsedMeeting;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析南大教务 YPSJDD 上课时间地点字符串（参考 Viyangle/CourseCompass parseYpsjdd + parseWeeksText）。
 *
 * <p>支持：
 * <ul>
 *   <li>完整多段："周五 5-7节 1-18周 苏教B206, 周六 2-4节 1-18周 苏教B206"</li>
 *   <li>续写段省略星期与节次："周三 7-8节 4-6周(双), 10周, 14周 费A-310"</li>
 *   <li>单双周局部修饰："3-11周(单),13-16周"</li>
 *   <li>自由时间："自由时间 2-18周 自由地点" → 返回空列表（不抛异常）</li>
 * </ul>
 */
public final class YpsjddParser {
    private static final Pattern DAY_PATTERN = Pattern.compile("(?:周|星期)([一二三四五六日天])");
    private static final Pattern PERIOD_PATTERN = Pattern.compile("(\\d{1,2})\\s*[-~—至]\\s*(\\d{1,2})\\s*节");
    private static final Pattern SINGLE_PERIOD_PATTERN = Pattern.compile("第?(\\d{1,2})\\s*节");
    private static final Pattern RANGE_PATTERN = Pattern.compile("(\\d{1,2})\\s*[-~—至]\\s*(\\d{1,2})");
    private static final Pattern WEEK_TOKEN_PATTERN = Pattern.compile("周");

    private static final Map<Character, Integer> DAY_MAP =
            Map.of(
                    '一', 1,
                    '二', 2,
                    '三', 3,
                    '四', 4,
                    '五', 5,
                    '六', 6,
                    '日', 7,
                    '天', 7);

    private YpsjddParser() {}

    public static boolean isFreeTime(String raw) {
        return raw != null && (raw.contains("自由时间") || raw.contains("不排课"));
    }

    public static List<ParsedMeeting> parse(String raw) {
        if (raw == null || raw.isBlank() || isFreeTime(raw)) {
            return List.of();
        }
        String normalized = toHalfWidth(raw).replace('，', ',').replace('；', ',').replace(';', ',');
        String[] parts = normalized.split(",\\s*");

        Map<String, Acc> grouped = new LinkedHashMap<>();
        Acc current = null;
        Integer day = null;
        Integer firstPeriod = null;
        Integer lastPeriod = null;

        for (String rawPart : parts) {
            String part = rawPart.trim();
            if (part.isEmpty()) {
                continue;
            }
            Matcher dayMatcher = DAY_PATTERN.matcher(part);
            boolean hasDay = dayMatcher.find();
            Matcher periodMatcher = PERIOD_PATTERN.matcher(part);
            boolean hasPeriodRange = periodMatcher.find();
            int periodEndIdx = -1;
            Integer parsedFirst = null;
            Integer parsedLast = null;

            if (hasPeriodRange) {
                int a = Integer.parseInt(periodMatcher.group(1));
                int b = Integer.parseInt(periodMatcher.group(2));
                parsedFirst = Math.max(1, Math.min(a, b));
                parsedLast = Math.min(12, Math.max(a, b));
                periodEndIdx = periodMatcher.end();
            } else if (hasDay) {
                Matcher single = SINGLE_PERIOD_PATTERN.matcher(part);
                if (single.find()) {
                    int p = Integer.parseInt(single.group(1));
                    parsedFirst = Math.max(1, Math.min(12, p));
                    parsedLast = parsedFirst;
                    periodEndIdx = single.end();
                }
            }

            boolean explicit = hasDay && parsedFirst != null && parsedLast != null;
            if (explicit) {
                day = DAY_MAP.get(dayMatcher.group(1).charAt(0));
                firstPeriod = parsedFirst;
                lastPeriod = parsedLast;
            } else if (hasDay) {
                // 仅有星期无节次，不误把教室号当节次
                continue;
            }

            if (day == null || firstPeriod == null || lastPeriod == null) {
                continue;
            }

            String after = explicit && periodEndIdx >= 0 ? part.substring(periodEndIdx).trim() : part;
            if (after.isEmpty()) {
                continue;
            }

            String[] tokens = after.split("\\s+", 2);
            String weekToken = tokens[0];
            if (!WEEK_TOKEN_PATTERN.matcher(weekToken).find()) {
                continue;
            }
            List<Integer> weeks = parseWeeksText(weekToken);
            if (weeks.isEmpty()) {
                continue;
            }
            String location = tokens.length > 1 ? tokens[1].trim() : "";

            Acc target;
            if (!explicit) {
                if (current == null) {
                    continue;
                }
                if (!location.isEmpty() && current.room.isEmpty()) {
                    current.room = location;
                }
                target = current;
            } else {
                String key = day + ":" + firstPeriod + ":" + lastPeriod + ":" + location;
                final int d = day;
                final int fp = firstPeriod;
                final int lp = lastPeriod;
                target = grouped.computeIfAbsent(key, k -> new Acc(d, fp, lp, location));
                current = target;
            }
            target.weeks.addAll(weeks);
        }

        List<ParsedMeeting> result = new ArrayList<>(grouped.size());
        for (Acc acc : grouped.values()) {
            if (!acc.weeks.isEmpty()) {
                result.add(
                        new ParsedMeeting(
                                acc.weekday,
                                acc.firstPeriod,
                                acc.lastPeriod,
                                List.copyOf(acc.weeks),
                                acc.room.isEmpty() ? "未指定教室" : acc.room));
            }
        }
        return result;
    }

    public static List<Integer> parseWeeksText(String input) {
        if (input == null || input.isBlank()) {
            return List.of();
        }
        String text =
                toHalfWidth(input)
                        .replace('（', '(')
                        .replace('）', ')')
                        .replace("第", "");
        String[] segments = text.split("[,，、;；\\s]+");
        Set<Integer> weeks = new TreeSet<>();
        for (String seg : segments) {
            String segment = seg.trim();
            if (segment.isEmpty()) {
                continue;
            }
            boolean odd = segment.contains("单");
            boolean even = segment.contains("双");
            String cleaned = segment.replaceAll("\\([^)]*\\)", "").replace("周", "");

            Matcher m = RANGE_PATTERN.matcher(cleaned);
            while (m.find()) {
                int left = Integer.parseInt(m.group(1));
                int right = Integer.parseInt(m.group(2));
                int from = Math.max(1, Math.min(left, right));
                int to = Math.min(32, Math.max(left, right));
                for (int w = from; w <= to; w++) {
                    if (odd && !even && w % 2 == 0) continue;
                    if (even && !odd && w % 2 == 1) continue;
                    weeks.add(w);
                }
            }
            String rest = RANGE_PATTERN.matcher(cleaned).replaceAll(" ");
            for (String token : rest.split("[^\\d]+")) {
                if (token.isEmpty()) continue;
                int w = Integer.parseInt(token);
                if (w >= 1 && w <= 32) {
                    weeks.add(w);
                }
            }
        }
        return new ArrayList<>(weeks);
    }

    private static String toHalfWidth(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '０' && c <= '９') {
                sb.append((char) (c - 0xFEE0));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static final class Acc {
        final int weekday;
        final int firstPeriod;
        final int lastPeriod;
        final Set<Integer> weeks = new TreeSet<>();
        String room;

        Acc(int weekday, int firstPeriod, int lastPeriod, String room) {
            this.weekday = weekday;
            this.firstPeriod = firstPeriod;
            this.lastPeriod = lastPeriod;
            this.room = room == null ? "" : room;
        }
    }
}
