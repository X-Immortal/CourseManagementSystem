package edu.course.schoolsync;

import edu.course.schoolsync.SchoolSyncModels.NjuBundle;
import edu.course.schoolsync.SchoolSyncModels.RawOfferingRow;
import edu.course.schoolsync.SchoolSyncModels.RawTimetableRow;
import edu.course.schoolsync.SchoolSyncModels.RawTranscriptRow;
import edu.course.schoolsync.SchoolSyncModels.SourceStatus;
import edu.course.schoolsync.SchoolSyncModels.StudentProfile;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 离线脱敏测试夹具（供 SCHOOL_SYNC_MODE=fixture 与自动化测试使用）。
 */
public final class SchoolSyncFixture {
    private SchoolSyncFixture() {}

    public static NjuBundle sampleBundle() {
        OffsetDateTime now = OffsetDateTime.now();
        StudentProfile profile = new StudentProfile("南大测试学生", "软件学院", "软件工程", 2024);

        List<RawTimetableRow> timetable =
                List.of(
                        new RawTimetableRow(
                                "FIXTURE-2026-1-SE301-01",
                                "25000310",
                                "软件工程与计算 I",
                                "01",
                                new BigDecimal("4.00"),
                                "刘钦,丁二玉",
                                "仙林校区",
                                "周五 5-7节 1-18周 仙Ⅱ-301, 周六 2-4节 1-18周 仙Ⅱ-301",
                                "软件学院",
                                "核心",
                                "指选"),
                        new RawTimetableRow(
                                "FIXTURE-2026-1-HCI-01",
                                "25000520",
                                "人机交互系统",
                                "01",
                                new BigDecimal("2.00"),
                                "张明",
                                "仙林校区",
                                "周三 7-8节 4-6周(双), 10周, 14周 费A-310",
                                "软件学院",
                                "选修",
                                "自选"),
                        new RawTimetableRow(
                                "FIXTURE-2026-1-FREE-01",
                                "00010999",
                                "劳动教育实践",
                                "01",
                                new BigDecimal("1.00"),
                                "教务实践组",
                                "仙林校区",
                                "自由时间 2-18周 自由地点",
                                "本科生院",
                                "通修",
                                "自选"));

        List<RawTranscriptRow> transcript =
                List.of(
                        new RawTranscriptRow(
                                "2024-2025-1",
                                "00010010",
                                "思想道德与法治",
                                new BigDecimal("3.00"),
                                new BigDecimal("91.00"),
                                "91",
                                true,
                                "马克思主义学院",
                                "通修"),
                        new RawTranscriptRow(
                                "2024-2025-2",
                                "25000110",
                                "计算系统基础",
                                new BigDecimal("4.00"),
                                new BigDecimal("52.00"),
                                "52",
                                false,
                                "软件学院",
                                "平台"),
                        new RawTranscriptRow(
                                "2024-2025-2",
                                "25000110",
                                "计算系统基础",
                                new BigDecimal("4.00"),
                                new BigDecimal("86.00"),
                                "86",
                                true,
                                "软件学院",
                                "平台"),
                        new RawTranscriptRow(
                                "2025-2026-1",
                                "25000210",
                                "数据结构与算法",
                                new BigDecimal("4.00"),
                                new BigDecimal("89.00"),
                                "89",
                                true,
                                "软件学院",
                                "核心"));

        List<RawOfferingRow> offerings =
                List.of(
                        new RawOfferingRow(
                                "FIXTURE-2026-1-SE301-01",
                                "25000310",
                                "软件工程与计算 I",
                                "01",
                                new BigDecimal("4.00"),
                                "刘钦,丁二玉",
                                "仙林校区",
                                "软件学院",
                                "核心",
                                "周五 5-7节 1-18周 仙Ⅱ-301, 周六 2-4节 1-18周 仙Ⅱ-301",
                                60,
                                48),
                        new RawOfferingRow(
                                "FIXTURE-2026-1-HCI-01",
                                "25000520",
                                "人机交互系统",
                                "01",
                                new BigDecimal("2.00"),
                                "张明",
                                "仙林校区",
                                "软件学院",
                                "选修",
                                "周三 7-8节 4-6周(双), 10周, 14周 费A-310",
                                45,
                                32),
                        new RawOfferingRow(
                                "FIXTURE-2026-1-OS-01",
                                "25000410",
                                "操作系统",
                                "01",
                                new BigDecimal("4.00"),
                                "王老师",
                                "仙林校区",
                                "软件学院",
                                "核心",
                                "周二 3-4节 1-16周 仙Ⅱ-202, 周四 3-4节 1-16周 仙Ⅱ-202",
                                80,
                                55),
                        new RawOfferingRow(
                                "FIXTURE-2026-1-DB-01",
                                "25000420",
                                "数据库系统原理",
                                "01",
                                new BigDecimal("3.00"),
                                "李老师",
                                "仙林校区",
                                "软件学院",
                                "核心",
                                "周一 5-6节 1-16周 仙Ⅰ-104",
                                70,
                                40),
                        new RawOfferingRow(
                                "FIXTURE-2026-1-FREE-01",
                                "00010999",
                                "劳动教育实践",
                                "01",
                                new BigDecimal("1.00"),
                                "教务实践组",
                                "仙林校区",
                                "本科生院",
                                "通修",
                                "自由时间 2-18周 自由地点",
                                200,
                                120));

        List<SourceStatus> sources =
                List.of(
                        new SourceStatus("transcript", "成绩与已修记录", "ok", transcript.size(), transcript.size() + " 条成绩记录（离线夹具）"),
                        new SourceStatus("timetable", "本学期课表", "ok", timetable.size(), "2026-2027-1 · " + timetable.size() + " 门在修（离线夹具）"),
                        new SourceStatus("catalog", "开课与教学班", "ok", offerings.size(), "2026-2027-1 · " + offerings.size() + " 个教学班（下学期未发布，已回落本学期）"));

        return new NjuBundle(
                now,
                profile,
                "2026-2027-1",
                "2026-2027-1",
                false,
                timetable,
                transcript,
                offerings,
                null,
                sources);
    }
}
