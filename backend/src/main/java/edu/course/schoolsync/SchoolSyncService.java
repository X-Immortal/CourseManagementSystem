package edu.course.schoolsync;

import edu.course.schoolsync.SchoolSyncModels.NjuBundle;
import edu.course.schoolsync.SchoolSyncModels.ParsedMeeting;
import edu.course.schoolsync.SchoolSyncModels.ProgramCatalogBundle;
import edu.course.schoolsync.SchoolSyncModels.RawOfferingRow;
import edu.course.schoolsync.SchoolSyncModels.RawProgramCatalogItem;
import edu.course.schoolsync.SchoolSyncModels.RawProgramCourse;
import edu.course.schoolsync.SchoolSyncModels.RawProgramNode;
import edu.course.schoolsync.SchoolSyncModels.RawTimetableRow;
import edu.course.schoolsync.SchoolSyncModels.RawTranscriptRow;
import edu.course.schoolsync.SchoolSyncModels.SourceStatus;
import edu.course.schoolsync.SchoolSyncModels.StartSyncResponse;
import edu.course.schoolsync.SchoolSyncModels.SyncRunView;
import edu.course.schoolsync.SchoolSyncModels.SyncStatusView;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.Date;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SchoolSyncService {
    private static final Logger log = LoggerFactory.getLogger(SchoolSyncService.class);
    private static final String SYNC_SOURCE = "SCHOOL_SYNC";
    private static final Pattern TERM_CODE_PATTERN = Pattern.compile("^(\\d{4})-(\\d{4})-([123])$");

    private static final Map<String, LocalDate> KNOWN_TERM_STARTS =
            Map.of(
                    "2024-2025-1", LocalDate.of(2024, 9, 2),
                    "2024-2025-2", LocalDate.of(2025, 2, 17),
                    "2025-2026-1", LocalDate.of(2025, 9, 1),
                    "2025-2026-2", LocalDate.of(2026, 3, 2),
                    "2026-2027-1", LocalDate.of(2026, 9, 7),
                    "2026-2027-2", LocalDate.of(2027, 2, 22),
                    "2027-2028-1", LocalDate.of(2027, 9, 6));

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final SchoolSyncProperties props;
    private final NjuEhallClient ehallClient;
    private final SchoolAuthGatewayService gateway;
    private final ExecutorService syncExecutor = Executors.newCachedThreadPool();

    public SchoolSyncService(
            JdbcTemplate jdbc,
            ObjectMapper mapper,
            SchoolSyncProperties props,
            NjuEhallClient ehallClient,
            SchoolAuthGatewayService gateway) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.props = props;
        this.ehallClient = ehallClient;
        this.gateway = gateway;
    }

    public StartSyncResponse startSync(long studentId) {
        String sourceMode = props.isFixtureMode() ? "FIXTURE" : "LIVE";
        String initialStatus = props.isFixtureMode() ? "RUNNING" : "PENDING_AUTH";
        Long runId =
                jdbc.queryForObject(
                        """
                        INSERT INTO school_sync_run(student_id, status, source_mode)
                        VALUES (?, ?, ?)
                        RETURNING id
                        """,
                        Long.class,
                        studentId,
                        initialStatus,
                        sourceMode);
        if (runId == null) {
            throw new IllegalStateException("创建同步任务失败");
        }

        if (props.isFixtureMode()) {
            NjuBundle bundle = SchoolSyncFixture.sampleBundle();
            applyBundle(runId, studentId, bundle);
            return new StartSyncResponse(runId, "APPLIED", sourceMode, null);
        }

        String state = gateway.createAuthSession(runId, studentId);
        return new StartSyncResponse(
                runId,
                "PENDING_AUTH",
                sourceMode,
                "/api/school-sync/auth/start?state=" + state);
    }

    private static List<Integer> recentFourEntryYears() {
        LocalDate today = LocalDate.now();
        int latest = today.getMonthValue() >= 8 ? today.getYear() : today.getYear() - 1;
        return List.of(latest - 3, latest - 2, latest - 1, latest);
    }

    public StartSyncResponse startAdminProgramSync(
            long adminId, List<Integer> rawYears, String keyword, boolean fullYear) {
        List<Integer> years =
                rawYears == null || rawYears.isEmpty()
                        ? recentFourEntryYears()
                        : rawYears.stream()
                                .filter(y -> y != null && y >= 2018 && y <= 2030)
                                .distinct()
                                .sorted()
                                .toList();
        if (years.isEmpty()) {
            years = recentFourEntryYears();
        }
        String cleanKeyword = fullYear || keyword == null ? "" : keyword.trim();
        String sourceMode = props.isFixtureMode() ? "FIXTURE" : "LIVE";
        String initialStatus = props.isFixtureMode() ? "RUNNING" : "PENDING_AUTH";
        Long runId =
                jdbc.queryForObject(
                        """
                        INSERT INTO school_sync_run(student_id, status, source_mode)
                        VALUES (?, ?, ?)
                        RETURNING id
                        """,
                        Long.class,
                        adminId,
                        initialStatus,
                        sourceMode);
        if (runId == null) {
            throw new IllegalStateException("创建培养方案同步任务失败");
        }
        if (props.isFixtureMode()) {
            List<RawProgramCatalogItem> sample = new ArrayList<>();
            List<SourceStatus> sources = new ArrayList<>();
            String major = cleanKeyword.isEmpty() ? "计算机科学与技术" : cleanKeyword;
            for (int y : years) {
                List<RawProgramNode> nodes =
                        List.of(
                                new RawProgramNode(
                                        "root-gen", "", "通识通修课程", 1, new BigDecimal("50.00"), 0, 0, "", ""),
                                new RawProgramNode(
                                        "leaf-gen", "root-gen", "通识课程", 1, new BigDecimal("11.00"), 0, 0, "通识课程", ""),
                                new RawProgramNode(
                                        "root-major", "", "学科专业课程", 2, new BigDecimal("60.00"), 0, 0, "", ""),
                                new RawProgramNode(
                                        "leaf-core", "root-major", "专业核心课程", 1, new BigDecimal("30.00"), 0, 0, "专业核心课程", ""));
                List<RawProgramCourse> courses =
                        List.of(
                                new RawProgramCourse(
                                        "leaf-core",
                                        "22000010",
                                        "数据结构与算法",
                                        new BigDecimal("4.00"),
                                        "计算机学院",
                                        "专业核心课程",
                                        true));
                sample.add(
                        new RawProgramCatalogItem(
                                "NJU-" + y + "-IMPORT",
                                y + "级" + major + "主修培养方案",
                                major,
                                y,
                                "主修",
                                new BigDecimal("150.00"),
                                "由南大培养方案库导入",
                                nodes,
                                courses));
                sources.add(new SourceStatus("program-" + y, y + " 级检索", "ok", 1, "匹配 1 个候选方案"));
            }
            applyAdminProgramCatalog(
                    runId, new ProgramCatalogBundle(OffsetDateTime.now(), sample, sources));
            return new StartSyncResponse(runId, "APPLIED", sourceMode, null);
        }

        String state =
                gateway.createAdminProgramSession(runId, adminId, years, cleanKeyword, fullYear);
        return new StartSyncResponse(
                runId,
                "PENDING_AUTH",
                sourceMode,
                "/api/school-sync/auth/start?state=" + state);
    }

    public void dispatchAdminProgramSync(
            long runId,
            long adminId,
            List<Integer> years,
            String keyword,
            boolean fullYear,
            MemoryCookieJar jar) {
        jdbc.update("UPDATE school_sync_run SET status = 'RUNNING' WHERE id = ?", runId);
        CompletableFuture.runAsync(
                () -> {
                    try {
                        Set<String> existingCodes = new HashSet<>();
                        Set<String> existingKeys = new HashSet<>();
                        List<Map<String, Object>> existingDetailed =
                                jdbc.queryForList(
                                        """
                                        SELECT v.code, v.major, v.entry_year, v.study_type
                                        FROM program_version v
                                        WHERE (SELECT count(*) FROM program_category c WHERE c.version_id = v.id) > 1
                                        """);
                        for (Map<String, Object> row : existingDetailed) {
                            existingCodes.add(String.valueOf(row.get("code")));
                            existingKeys.add(
                                    row.get("entry_year")
                                            + "|"
                                            + row.get("major")
                                            + "|"
                                            + row.get("study_type"));
                        }

                        ProgramCatalogBundle bundle =
                                ehallClient.fetchProgramCatalog(
                                        jar,
                                        years,
                                        keyword,
                                        fullYear,
                                        existingCodes,
                                        existingKeys,
                                        progressSources -> {
                                            String snapJson = toJson(Map.of("sources", progressSources));
                                            jdbc.update(
                                                    "UPDATE school_sync_run SET summary = CAST(? AS jsonb) WHERE id = ?",
                                                    snapJson,
                                                    runId);
                                        });
                        applyAdminProgramCatalog(runId, bundle);
                    } catch (Exception e) {
                        log.error("南大培养方案同步任务 {} 执行失败: {}", runId, e.getMessage());
                        markFailed(runId, "培养方案同步失败：" + safeMessage(e));
                    } finally {
                        jar.clear();
                    }
                },
                syncExecutor);
    }

    @Transactional
    public void applyAdminProgramCatalog(long runId, ProgramCatalogBundle bundle) {
        int inserted = 0;
        int updated = 0;
        int skippedDetailed = 0;
        int skippedEmpty = 0;

        Map<String, Long> courseIdCache = new HashMap<>();
        jdbc.query(
                "SELECT code, id FROM course",
                rs -> {
                    courseIdCache.put(rs.getString("code"), rs.getLong("id"));
                });

        for (RawProgramCatalogItem item : bundle.programs()) {
            if (item.code() == null || item.code().isBlank() || item.gradeYear() == null) continue;
            if (item.nodes() == null || item.nodes().isEmpty()) {
                skippedEmpty++;
                continue;
            }
            UpsertProgramResult res = upsertDetailedProgram(item, courseIdCache);
            switch (res.outcome()) {
                case INSERTED -> inserted++;
                case UPDATED -> updated++;
                case KEPT_EXISTING -> skippedDetailed++;
            }
        }

        List<SourceStatus> finalSources = new ArrayList<>(bundle.sources());
        finalSources.add(
                new SourceStatus(
                        "summary",
                        "入库汇总",
                        "ok",
                        inserted + updated,
                        String.format(
                                "新增完整方案 %d 个、更新 %d 个、保留已有完整方案 %d 个%s",
                                inserted,
                                updated,
                                skippedDetailed,
                                skippedEmpty > 0 ? "（跳过无结构 " + skippedEmpty + " 个）" : "")));
        boolean anyError = bundle.sources().stream().anyMatch(s -> "error".equals(s.status()));
        boolean anyOk = inserted + updated + skippedDetailed > 0;
        String finalStatus = anyError ? (anyOk ? "PARTIAL" : "FAILED") : "APPLIED";
        String summaryJson = toJson(Map.of("sources", finalSources));
        jdbc.update(
                """
                UPDATE school_sync_run
                SET status = ?, summary = CAST(? AS jsonb), error_message = ?, finished_at = now()
                WHERE id = ?
                """,
                finalStatus,
                summaryJson,
                anyOk
                        ? null
                        : (anyError
                                ? "未能从南大培养方案库读取数据，请确认已登录并重试"
                                : "未找到匹配的完整培养方案，请更换年级或关键词重试"),
                runId);
    }

    private enum ProgramOutcome {
        INSERTED,
        UPDATED,
        KEPT_EXISTING
    }

    private record UpsertProgramResult(long versionId, ProgramOutcome outcome) {}

    private UpsertProgramResult upsertDetailedProgram(RawProgramCatalogItem item) {
        return upsertDetailedProgram(item, null);
    }

    private UpsertProgramResult upsertDetailedProgram(
            RawProgramCatalogItem item, Map<String, Long> courseIdCache) {
        String studyType =
                item.studyType() == null || item.studyType().isBlank() ? "主修" : item.studyType().trim();
        BigDecimal credits =
                item.minCredits() != null && item.minCredits().compareTo(BigDecimal.ZERO) > 0
                        ? item.minCredits()
                        : new BigDecimal("150.00");
        String notes =
                item.requirementText() == null || item.requirementText().isBlank()
                        ? "导入自南京大学本科人才培养方案库"
                        : item.requirementText().trim();

        // 1) 检查是否已有同 code 或同 (entry_year, major, study_type) 的完整精细方案
        List<Map<String, Object>> byCode =
                jdbc.queryForList(
                        """
                        SELECT v.id, (SELECT count(*) FROM program_category c WHERE c.version_id = v.id) AS cat_count
                        FROM program_version v
                        WHERE v.code = ?
                        """,
                        item.code());
        if (byCode.isEmpty() && item.gradeYear() != null && item.major() != null && !item.major().isBlank()) {
            List<Map<String, Object>> byNatural =
                    jdbc.queryForList(
                            """
                            SELECT v.id, (SELECT count(*) FROM program_category c WHERE c.version_id = v.id) AS cat_count
                            FROM program_version v
                            WHERE v.entry_year = ? AND v.major = ? AND v.study_type = ?
                            ORDER BY (SELECT count(*) FROM program_category c WHERE c.version_id = v.id) DESC, v.id ASC
                            LIMIT 1
                            """,
                            item.gradeYear(),
                            item.major(),
                            studyType);
            if (!byNatural.isEmpty()) {
                long existingId = ((Number) byNatural.get(0).get("id")).longValue();
                int catCount = ((Number) byNatural.get(0).get("cat_count")).intValue();
                if (catCount > 1) {
                    return new UpsertProgramResult(existingId, ProgramOutcome.KEPT_EXISTING);
                }
            }
        }

        long versionId;
        ProgramOutcome outcome;
        if (byCode.isEmpty()) {
            Long id =
                    jdbc.queryForObject(
                            """
                            INSERT INTO program_version(code, name, major, entry_year, study_type, min_credits, notes)
                            VALUES (?, ?, ?, ?, ?, ?, ?)
                            RETURNING id
                            """,
                            Long.class,
                            item.code(),
                            item.name(),
                            item.major(),
                            item.gradeYear(),
                            studyType,
                            credits,
                            notes);
            if (id == null) {
                throw new IllegalStateException("写入培养方案版本失败");
            }
            versionId = id;
            outcome = ProgramOutcome.INSERTED;
        } else {
            versionId = ((Number) byCode.get(0).get("id")).longValue();
            int catCount = ((Number) byCode.get(0).get("cat_count")).intValue();
            if (catCount > 1) {
                return new UpsertProgramResult(versionId, ProgramOutcome.KEPT_EXISTING);
            }
            jdbc.update(
                    """
                    UPDATE program_version
                    SET name = ?, major = ?, entry_year = ?, study_type = ?, min_credits = ?, notes = ?
                    WHERE id = ?
                    """,
                    item.name(),
                    item.major(),
                    item.gradeYear(),
                    studyType,
                    credits,
                    notes,
                    versionId);
            // 旧空壳仅在未被成绩记录引用时清理重建
            Integer refCount =
                    jdbc.queryForObject(
                            "SELECT count(*) FROM course_result WHERE version_id = ?",
                            Integer.class,
                            versionId);
            if (refCount != null && refCount > 0) {
                return new UpsertProgramResult(versionId, ProgramOutcome.KEPT_EXISTING);
            }
            jdbc.update("DELETE FROM program_pool WHERE version_id = ?", versionId);
            jdbc.update("DELETE FROM program_match_rule WHERE version_id = ?", versionId);
            jdbc.update("DELETE FROM program_category WHERE version_id = ?", versionId);
            outcome = ProgramOutcome.UPDATED;
        }

        // 2) 创建根节点
        Long rootId =
                jdbc.queryForObject(
                        """
                        INSERT INTO program_category(version_id, parent_id, name, min_credits, min_courses, notes)
                        VALUES (?, NULL, ?, ?, 0, ?)
                        RETURNING id
                        """,
                        Long.class,
                        versionId,
                        item.name(),
                        credits,
                        "毕业总学分要求");
        if (rootId == null) {
            throw new IllegalStateException("写入培养方案根节点失败");
        }

        // 3) 按拓扑层级插入全部模块树节点
        List<RawProgramNode> sortedNodes =
                item.nodes().stream()
                        .sorted(Comparator.comparingDouble(RawProgramNode::sortOrder))
                        .toList();
        Set<String> allKzhs = new HashSet<>();
        for (RawProgramNode n : sortedNodes) {
            allKzhs.add(n.kzh());
        }
        Map<String, Long> kzhToCatId = new LinkedHashMap<>();
        List<RawProgramNode> remaining = new ArrayList<>(sortedNodes);
        int maxPasses = remaining.size() + 2;
        for (int pass = 0; pass < maxPasses && !remaining.isEmpty(); pass++) {
            List<RawProgramNode> nextRemaining = new ArrayList<>();
            boolean progressed = false;
            for (RawProgramNode node : remaining) {
                String parentKzh = node.parentKzh();
                Long parentCatId;
                if (parentKzh == null || parentKzh.isBlank() || !allKzhs.contains(parentKzh)) {
                    parentCatId = rootId;
                } else {
                    parentCatId = kzhToCatId.get(parentKzh);
                    if (parentCatId == null) {
                        nextRemaining.add(node);
                        continue;
                    }
                }
                String choiceMode = node.minSubgroups() >= 1 ? "CHOOSE_K" : "ALL";
                int minSubgroups = node.minSubgroups() >= 1 ? node.minSubgroups() : 0;
                Long catId =
                        jdbc.queryForObject(
                                """
                                INSERT INTO program_category(
                                    version_id, parent_id, name, min_credits, min_courses, notes, choice_mode, min_subgroups
                                )
                                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                                RETURNING id
                                """,
                                Long.class,
                                versionId,
                                parentCatId,
                                node.name(),
                                node.minCredits() == null ? BigDecimal.ZERO : node.minCredits(),
                                Math.max(0, node.minCourses()),
                                node.notes() == null ? "" : node.notes(),
                                choiceMode,
                                minSubgroups);
                if (catId != null) {
                    kzhToCatId.put(node.kzh(), catId);
                    progressed = true;
                }
            }
            remaining = nextRemaining;
            if (!progressed) {
                for (RawProgramNode node : remaining) {
                    Long catId =
                            jdbc.queryForObject(
                                    """
                                    INSERT INTO program_category(
                                        version_id, parent_id, name, min_credits, min_courses, notes
                                    )
                                    VALUES (?, ?, ?, ?, ?, ?)
                                    RETURNING id
                                    """,
                                    Long.class,
                                    versionId,
                                    rootId,
                                    node.name(),
                                    node.minCredits() == null ? BigDecimal.ZERO : node.minCredits(),
                                    Math.max(0, node.minCourses()),
                                    node.notes() == null ? "" : node.notes());
                    if (catId != null) {
                        kzhToCatId.put(node.kzh(), catId);
                    }
                }
                break;
            }
        }

        // 4) 写入课程池（复用课程号缓存并批量写入）
        Set<Long> categoriesWithPool = new HashSet<>();
        if (item.courses() != null && !item.courses().isEmpty()) {
            List<Object[]> poolBatch = new ArrayList<>();
            for (RawProgramCourse c : item.courses()) {
                Long catId = kzhToCatId.get(c.kzh());
                if (catId == null) continue;
                Long cachedId = courseIdCache != null ? courseIdCache.get(c.courseCode()) : null;
                long courseId;
                if (cachedId != null) {
                    courseId = cachedId;
                } else {
                    courseId =
                            ensureCourse(
                                    c.courseCode(),
                                    c.courseName(),
                                    c.credits() == null ? BigDecimal.ZERO : c.credits(),
                                    c.department(),
                                    c.category());
                    if (courseIdCache != null) {
                        courseIdCache.put(c.courseCode(), courseId);
                    }
                }
                poolBatch.add(new Object[] {versionId, catId, courseId, c.required()});
                categoriesWithPool.add(catId);
            }
            if (!poolBatch.isEmpty()) {
                jdbc.batchUpdate(
                        """
                        INSERT INTO program_pool(version_id, category_id, course_id, required, counts_toward_total, rule_note)
                        VALUES (?, ?, ?, ?, true, '')
                        ON CONFLICT (category_id, course_id) DO NOTHING
                        """,
                        poolBatch);
            }
        }

        // 5) 为无显式课程池的「通识课程」节点自动补充按类别匹配规则
        for (RawProgramNode node : sortedNodes) {
            Long catId = kzhToCatId.get(node.kzh());
            if (catId == null || categoriesWithPool.contains(catId)) continue;
            if ("通识课程".equals(node.name()) || "通识课程".equals(node.courseCategory())) {
                jdbc.update(
                        """
                        INSERT INTO program_match_rule(
                            version_id, category_id, course_category, counts_toward_total, rule_note
                        )
                        VALUES (?, ?, '通识课程', true, '通识课程按课程类别自动匹配')
                        """,
                        versionId,
                        catId);
            }
        }

        return new UpsertProgramResult(versionId, outcome);
    }

    public void dispatchLiveSync(long runId, long studentId, MemoryCookieJar jar) {
        jdbc.update("UPDATE school_sync_run SET status = 'RUNNING' WHERE id = ?", runId);
        CompletableFuture.runAsync(
                () -> {
                    try {
                        NjuBundle bundle = ehallClient.fetchBundle(jar);
                        applyBundle(runId, studentId, bundle);
                    } catch (Exception e) {
                        log.error("南大教务同步任务 {} 执行失败: {}", runId, e.getMessage());
                        markFailed(runId, "同步失败：" + safeMessage(e));
                    } finally {
                        jar.clear();
                    }
                },
                syncExecutor);
    }

    @Transactional
    public void applyBundle(long runId, long studentId, NjuBundle bundle) {
        boolean anyOk =
                bundle.sources().stream()
                        .anyMatch(s -> "ok".equals(s.status()) || "partial".equals(s.status()));
        boolean anyError = bundle.sources().stream().anyMatch(s -> "error".equals(s.status()));
        if (!anyOk && bundle.timetable().isEmpty() && bundle.transcript().isEmpty() && bundle.offerings().isEmpty()) {
            markFailed(runId, "未能从学校接口获取到有效数据（旧快照仍保留）");
            return;
        }

        Long defaultTeacherId = resolvePlaceholderTeacherId();
        String currentTermCode =
                bundle.currentTermCode() != null && !bundle.currentTermCode().isBlank()
                        ? bundle.currentTermCode()
                        : "2026-2027-1";
        String catalogTermCode =
                bundle.catalogTermCode() != null && !bundle.catalogTermCode().isBlank()
                        ? bundle.catalogTermCode()
                        : currentTermCode;

        long currentTermId = ensureTerm(currentTermCode);
        long catalogTermId = catalogTermCode.equals(currentTermCode) ? currentTermId : ensureTerm(catalogTermCode);

        // 1) 写入全校开课与教学班（共享事实，按 external_section_key 幂等更新）
        Map<String, Long> sectionIdByKey = new HashMap<>();
        for (RawOfferingRow row : bundle.offerings()) {
            long courseId = ensureCourse(row.courseCode(), row.courseName(), row.credits(), row.department(), row.category());
            long sectionId =
                    upsertSection(
                            catalogTermId,
                            courseId,
                            defaultTeacherId,
                            row.externalSectionKey(),
                            row.classCode(),
                            row.teacher(),
                            row.campus(),
                            row.capacity(),
                            row.enrolledCount(),
                            row.rawSchedule(),
                            bundle.fetchedAt());
            sectionIdByKey.put(row.externalSectionKey(), sectionId);
        }

        // 2) 写入本人当前学期已选课表（严格按 student_id 隔离）
        boolean timetableOk =
                bundle.sources().stream().anyMatch(s -> "timetable".equals(s.key()) && "ok".equals(s.status()));
        if (timetableOk || !bundle.timetable().isEmpty()) {
            // 仅将当前学生在本学期旧选课置为非活跃，不影响其他学生
            jdbc.update(
                    """
                    UPDATE enrollment e
                    SET active = false, updated_at = now()
                    FROM section s
                    WHERE e.section_id = s.id AND e.student_id = ? AND s.term_id = ? AND e.active = true
                    """,
                    studentId,
                    currentTermId);

            for (RawTimetableRow row : bundle.timetable()) {
                long courseId =
                        ensureCourse(
                                row.courseCode(),
                                row.courseName(),
                                row.credits(),
                                row.department(),
                                row.category());
                Long sectionId =
                        currentTermId == catalogTermId ? sectionIdByKey.get(row.externalSectionKey()) : null;
                if (sectionId == null) {
                    sectionId =
                            upsertSection(
                                    currentTermId,
                                    courseId,
                                    defaultTeacherId,
                                    row.externalSectionKey(),
                                    row.classCode(),
                                    row.teacher(),
                                    row.campus(),
                                    50,
                                    null,
                                    row.rawSchedule(),
                                    bundle.fetchedAt());
                }
                String enrollSource =
                        row.selectType() != null && row.selectType().contains("指选") ? "ASSIGNED" : "SELF";
                jdbc.update(
                        """
                        INSERT INTO enrollment(student_id, section_id, source, active, updated_at, sync_source)
                        VALUES (?, ?, ?, true, now(), ?)
                        ON CONFLICT (student_id, section_id)
                        DO UPDATE SET source = EXCLUDED.source, active = true, updated_at = now(), sync_source = EXCLUDED.sync_source
                        """,
                        studentId,
                        sectionId,
                        enrollSource,
                        SYNC_SOURCE);
            }
        }

        // 3) 写入本人历年成绩（按 (termCode, courseCode) 去重合并，优先保留通过记录与更高分）
        boolean transcriptOk =
                bundle.sources().stream().anyMatch(s -> "transcript".equals(s.key()) && "ok".equals(s.status()));
        if (transcriptOk || !bundle.transcript().isEmpty()) {
            Map<String, RawTranscriptRow> deduped = new LinkedHashMap<>();
            for (RawTranscriptRow row : bundle.transcript()) {
                String termCode = row.termCode() == null || row.termCode().isBlank() ? currentTermCode : row.termCode();
                String key = termCode + "|" + row.courseCode();
                RawTranscriptRow prev = deduped.get(key);
                if (prev == null || shouldReplaceTranscript(prev, row)) {
                    deduped.put(key, row);
                }
            }
            for (var entry : deduped.entrySet()) {
                RawTranscriptRow row = entry.getValue();
                String termCode = row.termCode() == null || row.termCode().isBlank() ? currentTermCode : row.termCode();
                long termId = ensureTerm(termCode);
                String termName = termDisplayName(termId, termCode);
                long courseId =
                        ensureCourse(
                                row.courseCode(),
                                row.courseName(),
                                row.credits(),
                                row.department(),
                                row.category());
                BigDecimal score = row.score();
                String gradeLabel =
                        (row.gradeLabel() != null && !row.gradeLabel().isBlank())
                                ? row.gradeLabel()
                                : (score != null ? score.stripTrailingZeros().toPlainString() : (row.passed() ? "通过" : "未通过"));

                jdbc.update(
                        """
                        INSERT INTO course_result(
                            student_id, term_id, course_id, status, score, grade_label, passed,
                            review_note, course_code, course_name, term_name, catalog_credits,
                            confirmed_by, confirmed_name, confirmed_at, sync_source
                        )
                        VALUES (?, ?, ?, 'CONFIRMED', ?, ?, ?, '南大教务只读同步', ?, ?, ?, ?, ?, '南大教务同步', ?, ?)
                        ON CONFLICT (student_id, term_id, course_id)
                        DO UPDATE SET
                            status = 'CONFIRMED',
                            score = EXCLUDED.score,
                            grade_label = EXCLUDED.grade_label,
                            passed = EXCLUDED.passed,
                            course_code = EXCLUDED.course_code,
                            course_name = EXCLUDED.course_name,
                            term_name = EXCLUDED.term_name,
                            catalog_credits = EXCLUDED.catalog_credits,
                            confirmed_at = EXCLUDED.confirmed_at,
                            sync_source = EXCLUDED.sync_source
                        """,
                        studentId,
                        termId,
                        courseId,
                        score,
                        gradeLabel,
                        row.passed(),
                        row.courseCode(),
                        row.courseName(),
                        termName,
                        row.credits(),
                        studentId,
                        bundle.fetchedAt(),
                        SYNC_SOURCE);
            }
        }

        // 3.5) 若同步带回了学生本人的完整培养方案结构，则自动入库并绑定到该学生
        if (bundle.scheme() != null
                && bundle.scheme().nodes() != null
                && !bundle.scheme().nodes().isEmpty()
                && bundle.scheme().code() != null
                && !bundle.scheme().code().isBlank()) {
            Integer schemeYear =
                    bundle.scheme().gradeYear() != null
                            ? bundle.scheme().gradeYear()
                            : (bundle.profile() != null ? bundle.profile().gradeYear() : null);
            String schemeMajor =
                    bundle.scheme().major() != null && !bundle.scheme().major().isBlank()
                            ? bundle.scheme().major()
                            : (bundle.profile() != null && bundle.profile().major() != null
                                    ? bundle.profile().major()
                                    : bundle.scheme().name());
            if (schemeYear != null && schemeMajor != null && !schemeMajor.isBlank()) {
                UpsertProgramResult programResult =
                        upsertDetailedProgram(
                                new RawProgramCatalogItem(
                                        bundle.scheme().code(),
                                        bundle.scheme().name(),
                                        schemeMajor,
                                        schemeYear,
                                        "主修",
                                        bundle.scheme().minCredits(),
                                        bundle.scheme().requirementText(),
                                        bundle.scheme().nodes(),
                                        bundle.scheme().courses()));
                jdbc.update(
                        """
                        INSERT INTO student_program(student_id, version_id)
                        VALUES (?, ?)
                        ON CONFLICT (student_id) DO UPDATE SET version_id = EXCLUDED.version_id
                        """,
                        studentId,
                        programResult.versionId());
            }
        }

        // 4) 更新运行记录与学生快照状态
        String finalStatus = anyError ? "PARTIAL" : "APPLIED";
        String summaryJson = toJson(Map.of("sources", bundle.sources()));
        Map<String, Object> profileMap = new LinkedHashMap<>();
        if (bundle.profile() != null) {
            if (bundle.profile().college() != null && !bundle.profile().college().isBlank()) {
                profileMap.put("college", bundle.profile().college());
            }
            if (bundle.profile().major() != null && !bundle.profile().major().isBlank()) {
                profileMap.put("major", bundle.profile().major());
            }
            if (bundle.profile().gradeYear() != null) {
                profileMap.put("gradeYear", bundle.profile().gradeYear());
            }
        }
        if (bundle.scheme() != null && bundle.scheme().name() != null && !bundle.scheme().name().isBlank()) {
            profileMap.put("schoolSchemeName", bundle.scheme().name());
            profileMap.put("schoolSchemeCredits", bundle.scheme().minCredits());
        }
        String profileJson = toJson(profileMap);

        jdbc.update(
                """
                UPDATE school_sync_run
                SET status = ?, current_term_code = ?, catalog_term_code = ?, term_published = ?,
                    summary = CAST(? AS jsonb), finished_at = now(), error_message = NULL
                WHERE id = ?
                """,
                finalStatus,
                currentTermCode,
                catalogTermCode,
                bundle.termPublished(),
                summaryJson,
                runId);

        jdbc.update(
                """
                INSERT INTO student_school_sync(
                    student_id, data_mode, active_run_id, current_term_id,
                    current_term_code, catalog_term_code, term_published, profile_summary, synced_at
                )
                VALUES (?, 'SCHOOL_SNAPSHOT', ?, ?, ?, ?, ?, CAST(? AS jsonb), ?)
                ON CONFLICT (student_id)
                DO UPDATE SET
                    data_mode = 'SCHOOL_SNAPSHOT',
                    active_run_id = EXCLUDED.active_run_id,
                    current_term_id = EXCLUDED.current_term_id,
                    current_term_code = EXCLUDED.current_term_code,
                    catalog_term_code = EXCLUDED.catalog_term_code,
                    term_published = EXCLUDED.term_published,
                    profile_summary = EXCLUDED.profile_summary,
                    synced_at = EXCLUDED.synced_at
                """,
                studentId,
                runId,
                currentTermId,
                currentTermCode,
                catalogTermCode,
                bundle.termPublished(),
                profileJson,
                bundle.fetchedAt());
    }

    public SyncRunView getRun(long studentId, long runId) {
        List<SyncRunView> rows =
                jdbc.query(
                        """
                        SELECT id, status, source_mode, current_term_code, catalog_term_code,
                               term_published, summary::text, error_message, created_at, finished_at
                        FROM school_sync_run
                        WHERE id = ? AND student_id = ?
                        """,
                        (rs, i) ->
                                new SyncRunView(
                                        rs.getLong("id"),
                                        rs.getString("status"),
                                        rs.getString("source_mode"),
                                        rs.getString("current_term_code"),
                                        rs.getString("catalog_term_code"),
                                        rs.getBoolean("term_published"),
                                        parseSources(rs.getString("summary")),
                                        rs.getString("error_message"),
                                        rs.getObject("created_at", OffsetDateTime.class),
                                        rs.getObject("finished_at", OffsetDateTime.class)),
                        runId,
                        studentId);
        if (rows.isEmpty()) {
            throw new DomainException(ErrorCode.NOT_FOUND, "未找到对应的同步记录");
        }
        return rows.get(0);
    }

    public SyncStatusView getStatus(long studentId) {
        String sourceMode = props.isFixtureMode() ? "FIXTURE" : "LIVE";
        List<SyncStatusView> rows =
                jdbc.query(
                        """
                        SELECT s.data_mode, s.active_run_id, s.current_term_id, s.current_term_code,
                               s.catalog_term_code, s.term_published, s.synced_at,
                               s.profile_summary::text AS profile_json,
                               r.summary::text AS run_summary
                        FROM student_school_sync s
                        LEFT JOIN school_sync_run r ON r.id = s.active_run_id
                        WHERE s.student_id = ?
                        """,
                        (rs, i) ->
                                new SyncStatusView(
                                        rs.getString("data_mode"),
                                        sourceMode,
                                        (Long) rs.getObject("active_run_id"),
                                        (Long) rs.getObject("current_term_id"),
                                        rs.getString("current_term_code"),
                                        rs.getString("catalog_term_code"),
                                        rs.getBoolean("term_published"),
                                        rs.getObject("synced_at", OffsetDateTime.class),
                                        parseMap(rs.getString("profile_json")),
                                        parseSources(rs.getString("run_summary"))),
                        studentId);
        if (rows.isEmpty()) {
            return new SyncStatusView(
                    "LOCAL_DEMO", sourceMode, null, null, null, null, false, null, Map.of(), List.of());
        }
        return rows.get(0);
    }

    @Transactional
    public void clearSnapshot(long studentId) {
        jdbc.update("DELETE FROM enrollment WHERE student_id = ? AND sync_source = ?", studentId, SYNC_SOURCE);
        jdbc.update("DELETE FROM course_result WHERE student_id = ? AND sync_source = ?", studentId, SYNC_SOURCE);
        jdbc.update(
                """
                UPDATE student_school_sync
                SET data_mode = 'LOCAL_DEMO', active_run_id = NULL, synced_at = NULL,
                    profile_summary = '{}'::jsonb
                WHERE student_id = ?
                """,
                studentId);
    }

    public void markFailed(long runId, String message) {
        jdbc.update(
                "UPDATE school_sync_run SET status = 'FAILED', error_message = ?, finished_at = now() WHERE id = ?",
                message,
                runId);
    }

    private long ensureTerm(String termCode) {
        List<Long> byCode =
                jdbc.query("SELECT id FROM term WHERE external_code = ?", (rs, i) -> rs.getLong(1), termCode);
        if (!byCode.isEmpty()) {
            return byCode.get(0);
        }
        // 兼容既有种子学期命名（如 "2026—2027 秋季学期" / "2025—2026 第一学期"）
        Matcher m = TERM_CODE_PATTERN.matcher(termCode);
        if (m.matches()) {
            String years = m.group(1) + "—" + m.group(2);
            String half = m.group(3);
            String keyword =
                    switch (half) {
                        case "1" -> "(第一学期|秋季学期)";
                        case "2" -> "(第二学期|春季学期)";
                        default -> "(暑期|第三学期)";
                    };
            List<Long> matched =
                    jdbc.query(
                            "SELECT id FROM term WHERE name ~ ? ORDER BY id LIMIT 1",
                            (rs, i) -> rs.getLong(1),
                            years + ".*" + keyword);
            if (!matched.isEmpty()) {
                long id = matched.get(0);
                jdbc.update("UPDATE term SET external_code = ? WHERE id = ? AND external_code IS NULL", termCode, id);
                return id;
            }
        }
        String displayName = formatTermName(termCode);
        LocalDate startsOn = KNOWN_TERM_STARTS.getOrDefault(termCode, inferTermStart(termCode));
        int weeks = termCode.endsWith("-3") ? 6 : 18;
        OffsetDateTime openAt = OffsetDateTime.now().minusDays(30);
        OffsetDateTime closeAt = OffsetDateTime.now().plusDays(90);
        Long inserted =
                jdbc.queryForObject(
                        """
                        INSERT INTO term(name, week_count, starts_on, enrollment_opens, enrollment_closes, external_code)
                        VALUES (?, ?, ?, ?, ?, ?)
                        ON CONFLICT (name) DO UPDATE SET external_code = COALESCE(term.external_code, EXCLUDED.external_code)
                        RETURNING id
                        """,
                        Long.class,
                        displayName,
                        weeks,
                        Date.valueOf(startsOn),
                        openAt,
                        closeAt,
                        termCode);
        return inserted != null ? inserted : 1L;
    }

    private long ensureCourse(
            String code, String name, BigDecimal credits, String department, String category) {
        String dept =
                department == null || department.isBlank() || "未标明院系".equals(department)
                        ? NjuEhallClient.inferDepartmentFromCode(code)
                        : department;
        String cat =
                category == null || category.isBlank()
                        ? NjuEhallClient.inferCategoryFromCode(code)
                        : category;
        BigDecimal safeCredits = credits == null || credits.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : credits;
        Long id =
                jdbc.queryForObject(
                        """
                        INSERT INTO course(code, name, credits, department, category, description)
                        VALUES (?, ?, ?, ?, ?, '')
                        ON CONFLICT (code) DO UPDATE SET
                            name = CASE WHEN course.name = '' THEN EXCLUDED.name ELSE course.name END,
                            department = CASE
                                WHEN course.department IN ('', '未标明院系') AND EXCLUDED.department NOT IN ('', '未标明院系')
                                THEN EXCLUDED.department
                                ELSE course.department
                            END
                        RETURNING id
                        """,
                        Long.class,
                        code,
                        name,
                        safeCredits,
                        dept,
                        cat);
        if (id != null) {
            linkReadingGroupIfApplicable(code, id);
            return id;
        }
        return 1L;
    }

    private void linkReadingGroupIfApplicable(String code, long courseId) {
        if (code == null || code.length() < 4) return;
        String groupCode =
                switch (code.substring(0, 4)) {
                    case "0041" -> "YUEDU-U1";
                    case "0042" -> "YUEDU-U2";
                    case "0043" -> "YUEDU-U3";
                    case "0044" -> "YUEDU-U4";
                    case "0045" -> "YUEDU-U5";
                    case "0046" -> "YUEDU-U6";
                    default -> null;
                };
        if (groupCode == null) return;
        jdbc.update(
                """
                INSERT INTO course_group_member(group_id, course_id)
                SELECT id, ? FROM course_group WHERE code = ?
                ON CONFLICT DO NOTHING
                """,
                courseId,
                groupCode);
    }

    private long upsertSection(
            long termId,
            long courseId,
            long teacherId,
            String externalKey,
            String rawClassCode,
            String teacherName,
            String campus,
            int capacity,
            Integer enrolledCount,
            String rawSchedule,
            OffsetDateTime syncedAt) {
        List<ParsedMeeting> meetings = YpsjddParser.parse(rawSchedule);
        String timeKind =
                !meetings.isEmpty()
                        ? "FIXED"
                        : (YpsjddParser.isFreeTime(rawSchedule) ? "FLEXIBLE" : "UNSCHEDULED");
        String safeCampus = campus == null || campus.isBlank() ? "未标明校区" : campus;
        int safeCap = Math.max(1, capacity);

        Long existingId =
                jdbc.query(
                                "SELECT id FROM section WHERE term_id = ? AND external_section_key = ?",
                                (rs, i) -> rs.getLong(1),
                                termId,
                                externalKey)
                        .stream()
                        .findFirst()
                        .orElse(null);

        long sectionId;
        if (existingId != null) {
            sectionId = existingId;
            jdbc.update(
                    """
                    UPDATE section
                    SET campus = ?, capacity = ?, time_kind = ?, status = 'PUBLISHED',
                        teacher_name_override = ?, raw_schedule_text = ?,
                        external_enrolled_count = COALESCE(?, external_enrolled_count),
                        synced_at = ?
                    WHERE id = ?
                    """,
                    safeCampus,
                    safeCap,
                    timeKind,
                    teacherName,
                    rawSchedule,
                    enrolledCount,
                    syncedAt,
                    sectionId);
        } else {
            String classCode = resolveUniqueClassCode(termId, courseId, rawClassCode, externalKey);
            Long inserted =
                    jdbc.queryForObject(
                            """
                            INSERT INTO section(
                                course_id, term_id, teacher_id, class_code, campus, capacity,
                                time_kind, status, external_section_key, teacher_name_override,
                                raw_schedule_text, external_enrolled_count, synced_at
                            )
                            VALUES (?, ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?, ?, ?, ?)
                            RETURNING id
                            """,
                            Long.class,
                            courseId,
                            termId,
                            teacherId,
                            classCode,
                            safeCampus,
                            safeCap,
                            timeKind,
                            externalKey,
                            teacherName,
                            rawSchedule,
                            enrolledCount,
                            syncedAt);
            sectionId = inserted != null ? inserted : 1L;
        }

        jdbc.update("DELETE FROM meeting WHERE section_id = ?", sectionId);
        for (ParsedMeeting m : meetings) {
            jdbc.update(
                    con -> {
                        var ps =
                                con.prepareStatement(
                                        """
                                        INSERT INTO meeting(section_id, weekday, first_period, last_period, weeks, room)
                                        VALUES (?, ?, ?, ?, ?, ?)
                                        """);
                        ps.setLong(1, sectionId);
                        ps.setInt(2, m.weekday());
                        ps.setInt(3, m.firstPeriod());
                        ps.setInt(4, m.lastPeriod());
                        Array arr = con.createArrayOf("integer", m.weeks().toArray(Integer[]::new));
                        ps.setArray(5, arr);
                        ps.setString(6, m.room());
                        return ps;
                    });
        }
        return sectionId;
    }

    private String resolveUniqueClassCode(long termId, long courseId, String rawClassCode, String externalKey) {
        String base = rawClassCode == null || rawClassCode.isBlank() ? "01" : rawClassCode.trim();
        Integer count =
                jdbc.queryForObject(
                        "SELECT count(*) FROM section WHERE term_id = ? AND course_id = ? AND class_code = ?",
                        Integer.class,
                        termId,
                        courseId,
                        base);
        if (count == null || count == 0) {
            return base;
        }
        String suffix =
                externalKey.length() > 6
                        ? externalKey.substring(externalKey.length() - 6)
                        : externalKey;
        return base + "-" + suffix;
    }

    private Long resolvePlaceholderTeacherId() {
        List<Long> teachers =
                jdbc.query("SELECT id FROM app_user WHERE role = 'TEACHER' ORDER BY id LIMIT 1", (rs, i) -> rs.getLong(1));
        if (!teachers.isEmpty()) {
            return teachers.get(0);
        }
        return jdbc.queryForObject("SELECT id FROM app_user ORDER BY id LIMIT 1", Long.class);
    }

    private String termDisplayName(long termId, String fallbackCode) {
        List<String> names = jdbc.query("SELECT name FROM term WHERE id = ?", (rs, i) -> rs.getString(1), termId);
        return names.isEmpty() ? formatTermName(fallbackCode) : names.get(0);
    }

    private static boolean shouldReplaceTranscript(RawTranscriptRow prev, RawTranscriptRow next) {
        if (!prev.passed() && next.passed()) return true;
        if (prev.passed() && !next.passed()) return false;
        if (prev.score() == null && next.score() != null) return true;
        if (prev.score() != null && next.score() != null) {
            return next.score().compareTo(prev.score()) > 0;
        }
        return false;
    }

    private static String formatTermName(String termCode) {
        Matcher m = TERM_CODE_PATTERN.matcher(termCode);
        if (m.matches()) {
            String suffix =
                    switch (m.group(3)) {
                        case "1" -> "第一学期";
                        case "2" -> "第二学期";
                        default -> "暑期学期";
                    };
            return m.group(1) + "—" + m.group(2) + " " + suffix;
        }
        return termCode;
    }

    private static LocalDate inferTermStart(String termCode) {
        Matcher m = TERM_CODE_PATTERN.matcher(termCode);
        if (m.matches()) {
            int y1 = Integer.parseInt(m.group(1));
            int y2 = Integer.parseInt(m.group(2));
            return switch (m.group(3)) {
                case "1" -> LocalDate.of(y1, 9, 1);
                case "2" -> LocalDate.of(y2, 2, 20);
                default -> LocalDate.of(y2, 6, 25);
            };
        }
        return LocalDate.of(2026, 9, 1);
    }

    private List<SourceStatus> parseSources(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            var root = mapper.readTree(json);
            var arr = root.get("sources");
            if (arr != null && arr.isArray()) {
                return mapper.treeToValue(arr, new TypeReference<List<SourceStatus>>() {});
            }
        } catch (Exception ignored) {
        }
        return List.of();
    }

    private Map<String, Object> parseMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return mapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ignored) {
            return Map.of();
        }
    }

    private String toJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static String safeMessage(Exception e) {
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }
}
