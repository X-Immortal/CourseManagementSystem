package edu.course.schoolsync;

import edu.course.schoolsync.SchoolSyncModels.NjuBundle;
import edu.course.schoolsync.SchoolSyncModels.ProgramCatalogBundle;
import edu.course.schoolsync.SchoolSyncModels.RawOfferingRow;
import edu.course.schoolsync.SchoolSyncModels.RawProgramCatalogItem;
import edu.course.schoolsync.SchoolSyncModels.RawProgramCourse;
import edu.course.schoolsync.SchoolSyncModels.RawProgramNode;
import edu.course.schoolsync.SchoolSyncModels.RawProgramScheme;
import edu.course.schoolsync.SchoolSyncModels.RawTimetableRow;
import edu.course.schoolsync.SchoolSyncModels.RawTranscriptRow;
import edu.course.schoolsync.SchoolSyncModels.SourceStatus;
import edu.course.schoolsync.SchoolSyncModels.StudentProfile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 南大 ehall（jwapp）只读客户端。
 *
 * <p>参考 Viyangle/CourseCompass 已验证接口，结合 appShow 预热刷新 _WEU 与并发分页；
 * 严格按数据源独立容错，单个接口失败绝不导致整单报废。
 */
@Component
public class NjuEhallClient {
    private static final Logger log = LoggerFactory.getLogger(NjuEhallClient.class);
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final Map<String, String> KNOWN_APP_IDS =
            Map.of(
                    "wdkb", "4770397878132218",
                    "cjcx", "4768574631264620",
                    "kcbcx", "4766960573884517",
                    "qxfacx", "4766860087431764");

    private static final Pattern TERM_NAME_PATTERN = Pattern.compile("(\\d{4}-\\d{4})学年\\s*第([12])学期");
    private static final Pattern TERM_CODE_PATTERN = Pattern.compile("^(\\d{4})-(\\d{4})-([12])$");

    private final SchoolSyncProperties props;
    private final ObjectMapper mapper;
    private final HttpClient http;

    public NjuEhallClient(SchoolSyncProperties props, ObjectMapper mapper) {
        this.props = props;
        this.mapper = mapper;
        this.http =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofMillis(props.getConnectTimeoutMs()))
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build();
    }

    public NjuBundle fetchBundle(MemoryCookieJar jar) {
        OffsetDateTime fetchedAt = OffsetDateTime.now();
        List<SourceStatus> sources = new ArrayList<>();

        // 1) 学生信息（wdkb / xyyj）
        StudentProfile profile = null;
        try {
            JsonNode info = postJwapp(jar, "wdkb", "/wdkb/modules/xskcb/cxxsjbxx.do", Map.of());
            List<JsonNode> rows = extractRows(info);
            if (!rows.isEmpty()) {
                JsonNode r = rows.get(0);
                profile =
                        new StudentProfile(
                                text(r, "XM", "XSXM"),
                                text(r, "YXMC", "YXDM_DISPLAY", "DWMC"),
                                text(r, "ZYMC", "ZYDM_DISPLAY"),
                                intOrNull(text(r, "XZNJ", "NJDM", "RXNJ")));
            }
        } catch (Exception e) {
            log.warn("读取 wdkb 学生信息失败: {}", e.getMessage());
        }

        // 2) 当前学期
        String currentTerm = "";
        try {
            JsonNode termResp = postJwapp(jar, "kcbcx", "/kcbcx/modules/bjkcb/dqxnxq.do", Map.of());
            List<JsonNode> rows = extractRows(termResp);
            if (!rows.isEmpty()) {
                currentTerm = text(rows.get(0), "DM", "XNXQDM");
            }
        } catch (Exception e) {
            log.warn("读取当前学期失败: {}", e.getMessage());
        }

        // 3) 可选：学业预警（仅用于补充学生信息 / 兜底当前学期 / 提取 PYFADM）
        String pyfadm = "";
        try {
            if (profile == null) {
                JsonNode info = postJwapp(jar, "xyyj", "/xyyj/modules/xsxyyjjg/cxxsjbxx.do", Map.of());
                List<JsonNode> rows = extractRows(info);
                if (!rows.isEmpty()) {
                    JsonNode r = rows.get(0);
                    profile =
                            new StudentProfile(
                                    text(r, "XM", "XSXM"),
                                    text(r, "YXMC", "YXDM_DISPLAY"),
                                    text(r, "ZYMC", "ZYDM_DISPLAY"),
                                    intOrNull(text(r, "XZNJ", "NJDM")));
                }
            }
            JsonNode warnResp =
                    postJwapp(
                            jar,
                            "xyyj",
                            "/xyyj/modules/xsxyyjjg/cxlbxssj.do",
                            Map.of("*order", "+XNXQDM,+KCH", "pageSize", "50", "pageNumber", "1"));
            List<JsonNode> warnRows = extractRows(warnResp);
            for (JsonNode row : warnRows) {
                String candidate = text(row, "PYFADM");
                if (!candidate.isEmpty()) {
                    pyfadm = candidate;
                    break;
                }
            }
            if (currentTerm.isEmpty()) {
                JsonNode batchResp = postJwapp(jar, "xyyj", "/xyyj/modules/xsxyyjjg/cxxsyjpcjg.do", Map.of());
                List<JsonNode> batches = extractRows(batchResp);
                if (!batches.isEmpty()) {
                    Matcher m = TERM_NAME_PATTERN.matcher(text(batches.get(0), "SCPCMC"));
                    if (m.find()) {
                        currentTerm = m.group(1) + "-" + m.group(2);
                    }
                }
            }
        } catch (Exception e) {
            log.debug("读取可选 xyyj 信息跳过: {}", e.getMessage());
        }

        // 4) 历年成绩（cjcx）
        List<RawTranscriptRow> transcript = new ArrayList<>();
        try {
            JsonNode cjResp =
                    postJwapp(
                            jar,
                            "cjcx",
                            "/cjcx/modules/cjcx/cxxscjd.do",
                            Map.of("pageSize", "300", "pageNumber", "1"));
            for (JsonNode row : extractRows(cjResp)) {
                String courseCode = text(row, "KCH", "KCDM");
                String courseName = text(row, "KCM", "KCMC");
                if (courseCode.isEmpty() || courseName.isEmpty()) {
                    continue;
                }
                String termCode = text(row, "XNXQDM");
                BigDecimal credits = decimalOrZero(text(row, "XF"));
                String rawScore = text(row, "ZCJ", "XSZCJMC", "CJ");
                BigDecimal numericScore = parseNumericScore(rawScore);
                String gradeLabel = numericScore == null ? rawScore : text(row, "DJCJ", "XSZCJMC");
                if ((gradeLabel == null || gradeLabel.isEmpty()) && numericScore == null) {
                    gradeLabel = "已记分";
                }
                boolean passed = determinePassed(text(row, "SFJG"), numericScore, rawScore);
                transcript.add(
                        new RawTranscriptRow(
                                termCode,
                                courseCode,
                                courseName,
                                credits,
                                numericScore,
                                gradeLabel,
                                passed,
                                text(row, "KKDWDM_DISPLAY", "KKXY"),
                                text(row, "KCXZDM_DISPLAY", "KCXZ")));
            }
            sources.add(new SourceStatus("transcript", "成绩与已修记录", "ok", transcript.size(), transcript.size() + " 条成绩记录"));
        } catch (Exception e) {
            log.warn("读取 cjcx 成绩失败: {}", e.getMessage());
            sources.add(new SourceStatus("transcript", "成绩与已修记录", "error", 0, "读取失败：" + safeReason(e)));
        }

        if (currentTerm.isEmpty()) {
            currentTerm = inferLatestTerm(transcript);
        }

        // 5) 我的课表（wdkb）：切回 wdkb 前显式激活 _WEU，防止被前置 cjcx/kcbcx 覆盖导致返回空 rows
        List<RawTimetableRow> timetable = new ArrayList<>();
        try {
            activateApp(jar, "wdkb");
            Map<String, String> params = new LinkedHashMap<>();
            if (!currentTerm.isEmpty()) {
                params.put("XNXQDM", currentTerm);
            }
            params.put("pageSize", "100");
            params.put("pageNumber", "1");
            JsonNode kbResp = postJwapp(jar, "wdkb", "/wdkb/modules/xskcb/cxxskclb.do", params);
            List<JsonNode> kbRows = extractRows(kbResp);
            if (kbRows.isEmpty()) {
                // 部分版本需通过 xskcb/xszxkb.do 或不带 XNXQDM 查询当前学期课表
                JsonNode altResp = postJwapp(jar, "wdkb", "/wdkb/modules/xskcb/cxxskclb.do", Map.of("pageSize", "100", "pageNumber", "1"));
                kbRows = extractRows(altResp);
            }
            if (kbRows.isEmpty() && !currentTerm.isEmpty()) {
                JsonNode altResp2 = postJwapp(jar, "wdkb", "/wdkb/modules/xskcb/xszxkb.do", Map.of("XNXQDM", currentTerm));
                kbRows = extractRows(altResp2);
            }
            log.info("wdkb 课表查询返回 {} 行（term={}）", kbRows.size(), currentTerm);
            for (JsonNode row : kbRows) {
                String courseCode = text(row, "KCH", "KCDM");
                if (courseCode.isEmpty()) {
                    continue;
                }
                String jxbmc = text(row, "JXBMC");
                String courseName =
                        firstNonEmpty(
                                text(row, "KCM", "KCMC"),
                                jxbmc.replaceFirst("\\d+班$", "").trim(),
                                courseCode);
                String classFromJxbmc = jxbmc.matches(".*?(\\d+)班$") ? jxbmc.replaceFirst("^.*?(\\d+)班$", "$1") : "";
                String classCode = firstNonEmpty(text(row, "KXH"), classFromJxbmc, "01");
                String teacher = text(row, "SKJS", "JSXM");
                String externalKey =
                        firstNonEmpty(
                                text(row, "JXBID"),
                                currentTerm + ":" + courseCode + ":" + classCode + ":" + teacher);
                timetable.add(
                        new RawTimetableRow(
                                externalKey,
                                courseCode,
                                courseName,
                                classCode,
                                decimalOrZero(text(row, "XF")),
                                teacher,
                                firstNonEmpty(text(row, "XXXQDM_DISPLAY", "XQMC"), "未标明校区"),
                                firstNonEmpty(text(row, "ZCXQJCDD", "YPSJDD", "SKSJDD")),
                                text(row, "KKDWDM_DISPLAY", "KKXY"),
                                text(row, "KCXZDM_DISPLAY", "KCLBDM_DISPLAY"),
                                firstNonEmpty(text(row, "XKLY_DISPLAY", "XKLXDM_DISPLAY", "XKFS"))));
            }
            sources.add(
                    new SourceStatus(
                            "timetable",
                            "本学期课表",
                            "ok",
                            timetable.size(),
                            (currentTerm.isEmpty() ? "" : currentTerm + " · ") + timetable.size() + " 门在修"));
        } catch (Exception e) {
            log.warn("读取 wdkb 课表失败: {}", e.getMessage());
            sources.add(new SourceStatus("timetable", "本学期课表", "error", 0, "读取失败：" + safeReason(e)));
        }

        // 6) 全校开课与教学班（kcbcx）：先激活 kcbcx _WEU，探测下学期是否发布，否则回落当前学期并并发分页
        String catalogTerm = currentTerm;
        boolean termPublished = false;
        List<RawOfferingRow> offerings = new ArrayList<>();
        if (!currentTerm.isEmpty()) {
            activateApp(jar, "kcbcx");
            String nextTerm = nextTermCode(currentTerm);
            if (!nextTerm.isEmpty()) {
                try {
                    JsonNode probe = queryKcbcxPage(jar, nextTerm, 1, 1);
                    if (!extractRows(probe).isEmpty()) {
                        catalogTerm = nextTerm;
                        termPublished = true;
                    }
                } catch (Exception ignored) {
                    // 下学期未发布时正常回落当前学期
                }
            }
            try {
                offerings = fetchAllOfferings(jar, catalogTerm);
                String detail =
                        catalogTerm
                                + " · "
                                + offerings.size()
                                + " 个教学班"
                                + (termPublished ? "（下学期已发布）" : "（下学期未发布，已回落本学期）");
                sources.add(
                        new SourceStatus(
                                "catalog",
                                "开课与教学班",
                                offerings.isEmpty() ? "partial" : "ok",
                                offerings.size(),
                                detail));
            } catch (Exception e) {
                log.warn("读取 kcbcx 开课失败: {}", e.getMessage());
                sources.add(new SourceStatus("catalog", "开课与教学班", "error", 0, "读取失败：" + safeReason(e)));
            }
        } else {
            sources.add(new SourceStatus("catalog", "开课与教学班", "partial", 0, "未能识别当前学期，跳过开课抓取"));
        }

        // 7) 可选：培养方案详情（qxfacx：完整模块树 + 课程池）
        RawProgramScheme scheme = null;
        if (!pyfadm.isEmpty()) {
            try {
                activateApp(jar, "qxfacx");
                RawProgramCatalogItem detail = fetchProgramDetail(jar, pyfadm, null);
                if (detail != null) {
                    scheme =
                            new RawProgramScheme(
                                    detail.code(),
                                    detail.name(),
                                    detail.major(),
                                    detail.gradeYear(),
                                    detail.minCredits(),
                                    detail.requirementText(),
                                    detail.nodes(),
                                    detail.courses());
                    sources.add(
                            new SourceStatus(
                                    "program",
                                    "校方培养方案",
                                    "ok",
                                    detail.courses().size(),
                                    detail.name()
                                            + " · "
                                            + detail.nodes().size()
                                            + " 个模块 / "
                                            + detail.courses().size()
                                            + " 门课程"));
                }
            } catch (Exception e) {
                log.debug("读取可选 qxfacx 培养方案跳过: {}", e.getMessage());
            }
        }

        return new NjuBundle(
                fetchedAt,
                profile,
                currentTerm,
                catalogTerm,
                termPublished,
                timetable,
                transcript,
                offerings,
                scheme,
                sources);
    }

    /** 按年级与模式（关键词或全年全量）从南大 qxfacx 拉取完整培养方案（含模块树与课程池）。 */
    public ProgramCatalogBundle fetchProgramCatalog(
            MemoryCookieJar jar,
            List<Integer> entryYears,
            String keyword,
            boolean fullYear,
            Set<String> existingDetailedCodes,
            Set<String> existingDetailedKeys,
            Consumer<List<SourceStatus>> progressCallback) {
        OffsetDateTime fetchedAt = OffsetDateTime.now();
        List<RawProgramCatalogItem> candidates = new ArrayList<>();
        List<SourceStatus> sources = new ArrayList<>();

        List<String> keywords = fullYear ? List.of() : splitKeywords(keyword);
        int maxFetch = fullYear ? 300 : (keywords.isEmpty() ? 5 : 15);
        Set<String> skipCodes = existingDetailedCodes == null ? Set.of() : existingDetailedCodes;
        Set<String> skipKeys = existingDetailedKeys == null ? Set.of() : existingDetailedKeys;
        int skippedExisting = 0;

        activateApp(jar, "qxfacx");
        int pageSize = 200;

        for (Integer year : entryYears) {
            if (year == null) continue;
            String yearStr = String.valueOf(year);
            int matchedCount = 0;
            try {
                String qs =
                        "[{\"name\":\"NJDM\",\"value\":\""
                                + yearStr
                                + "\",\"linkOpt\":\"and\",\"builder\":\"equal\"}]";
                for (int page = 1; page <= 5; page++) {
                    JsonNode resp =
                            postJwapp(
                                    jar,
                                    "qxfacx",
                                    "/qxfacx/modules/pyfacxepg/qxpyfacxzl.do",
                                    Map.of(
                                            "*json", "1",
                                            "querySetting", qs,
                                            "pageSize", String.valueOf(pageSize),
                                            "pageNumber", String.valueOf(page)));
                    List<JsonNode> rows = extractRows(resp);
                    if (rows.isEmpty()) break;
                    for (JsonNode r : rows) {
                        String code = text(r, "PYFADM", "WID");
                        String name = text(r, "PYFAMC");
                        if (code.isEmpty() || name.isEmpty()) continue;
                        String major = firstNonEmpty(text(r, "ZYMC", "ZYDM_DISPLAY"), extractMajorFromName(name));
                        if (major.isEmpty()) major = name;
                        Integer gradeYear = intOrNull(text(r, "NJDM", "XZNJ"));
                        if (gradeYear == null) gradeYear = year;
                        String studyType =
                                inferStudyType(
                                        firstNonEmpty(
                                                text(r, "FAXZDM_DISPLAY", "PYLXDM_DISPLAY"),
                                                text(r, "XLLXDM_DISPLAY", "XDLX_DISPLAY"),
                                                ""),
                                        name);
                        if (isNonMajorProgram(studyType, name)) {
                            continue;
                        }
                        if (!matchesKeywords(keywords, name, major, code)) {
                            continue;
                        }
                        String naturalKey = gradeYear + "|" + major + "|" + studyType;
                        if (skipCodes.contains(code) || skipKeys.contains(naturalKey)) {
                            skippedExisting++;
                            continue;
                        }
                        BigDecimal minCredits = decimalOrZero(text(r, "ZSYQXFXSZ", "ZDXF", "YQXF"));
                        String notes = firstNonEmpty(text(r, "XDYQ"), text(r, "PYMB"), "");
                        candidates.add(
                                new RawProgramCatalogItem(
                                        code, name, major, gradeYear, studyType, minCredits, notes));
                        matchedCount++;
                    }
                    int totalSize = extractTotalSize(resp, rows.size());
                    if (rows.size() < pageSize || page * pageSize >= totalSize) {
                        break;
                    }
                }
                sources.add(
                        new SourceStatus(
                                "program-" + yearStr,
                                yearStr + " 级检索",
                                matchedCount > 0 || skippedExisting > 0 ? "ok" : "partial",
                                matchedCount,
                                "待导入 " + matchedCount + " 个新方案"));
            } catch (Exception e) {
                log.warn("读取 {} 级 qxfacx 培养方案目录失败: {}", yearStr, e.getMessage());
                sources.add(
                        new SourceStatus(
                                "program-" + yearStr,
                                yearStr + " 级检索",
                                "error",
                                0,
                                "读取失败：" + safeReason(e)));
            }
        }

        int truncated = Math.max(0, candidates.size() - maxFetch);
        List<RawProgramCatalogItem> toFetch =
                candidates.size() > maxFetch ? candidates.subList(0, maxFetch) : candidates;
        int totalToFetch = toFetch.size();

        List<RawProgramCatalogItem> programs = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger completed = new AtomicInteger(0);
        AtomicInteger detailOk = new AtomicInteger(0);
        AtomicInteger detailEmpty = new AtomicInteger(0);

        if (totalToFetch > 0) {
            if (progressCallback != null) {
                List<SourceStatus> snap = new ArrayList<>(sources);
                snap.add(
                        new SourceStatus(
                                "program-details",
                                "完整结构与课程池",
                                "running",
                                0,
                                "正在拉取 0 / " + totalToFetch + " 个…"));
                progressCallback.accept(snap);
            }
            int threads = Math.min(4, totalToFetch);
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            try {
                List<CompletableFuture<Void>> futures = new ArrayList<>();
                for (RawProgramCatalogItem candidate : toFetch) {
                    futures.add(
                            CompletableFuture.runAsync(
                                    () -> {
                                        try {
                                            RawProgramCatalogItem detail =
                                                    fetchProgramDetail(jar, candidate.code(), candidate);
                                            if (detail != null && !detail.nodes().isEmpty()) {
                                                programs.add(detail);
                                                detailOk.incrementAndGet();
                                            } else {
                                                detailEmpty.incrementAndGet();
                                            }
                                        } catch (Exception e) {
                                            log.warn(
                                                    "拉取培养方案 {}({}) 详情失败: {}",
                                                    candidate.name(),
                                                    candidate.code(),
                                                    e.getMessage());
                                            detailEmpty.incrementAndGet();
                                        } finally {
                                            int done = completed.incrementAndGet();
                                            if (progressCallback != null
                                                    && (done % 5 == 0 || done == totalToFetch)) {
                                                List<SourceStatus> snap = new ArrayList<>(sources);
                                                snap.add(
                                                        new SourceStatus(
                                                                "program-details",
                                                                "完整结构与课程池",
                                                                "running",
                                                                detailOk.get(),
                                                                "已拉取 "
                                                                        + done
                                                                        + " / "
                                                                        + totalToFetch
                                                                        + " 个（成功 "
                                                                        + detailOk.get()
                                                                        + " 个）"));
                                                progressCallback.accept(snap);
                                            }
                                        }
                                    },
                                    pool));
                }
                CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
            } finally {
                pool.shutdownNow();
            }
        }

        StringBuilder detailSummary = new StringBuilder();
        detailSummary.append("拉取完整结构 ").append(detailOk.get()).append(" 个");
        if (skippedExisting > 0) {
            detailSummary.append("，已跳过库内完整方案 ").append(skippedExisting).append(" 个");
        }
        if (detailEmpty.get() > 0) {
            detailSummary.append("，无结构跳过 ").append(detailEmpty.get()).append(" 个");
        }
        if (truncated > 0) {
            detailSummary
                    .append("（单次上限 ")
                    .append(maxFetch)
                    .append(" 个，另有 ")
                    .append(truncated)
                    .append(" 个未拉取，请切换全年模式或缩小关键词）");
        }
        sources.add(
                new SourceStatus(
                        "program-details",
                        "完整结构与课程池",
                        detailOk.get() > 0 || skippedExisting > 0 ? "ok" : "partial",
                        detailOk.get(),
                        detailSummary.toString()));

        return new ProgramCatalogBundle(fetchedAt, new ArrayList<>(programs), sources);
    }

    /** 拉取单个培养方案的完整元数据、模块树（kzcx.do）与课程列表（kzkccxnddz.do）。 */
    public RawProgramCatalogItem fetchProgramDetail(
            MemoryCookieJar jar, String pyfadm, RawProgramCatalogItem fallback) throws Exception {
        if (pyfadm == null || pyfadm.isBlank()) return null;

        // 1) 基本信息 qxpyfacx.do
        String name = fallback != null ? fallback.name() : "";
        String major = fallback != null ? fallback.major() : "";
        Integer gradeYear = fallback != null ? fallback.gradeYear() : null;
        String studyType = fallback != null ? fallback.studyType() : "主修";
        BigDecimal minCredits = fallback != null ? fallback.minCredits() : BigDecimal.ZERO;
        String notes = fallback != null ? fallback.requirementText() : "";

        try {
            JsonNode metaResp =
                    postJwapp(
                            jar,
                            "qxfacx",
                            "/jwpubapp/modules/pyfa/qxpyfacx.do",
                            Map.of("PYFADM", pyfadm));
            List<JsonNode> metaRows = extractRows(metaResp);
            if (!metaRows.isEmpty()) {
                JsonNode r = metaRows.get(0);
                name = firstNonEmpty(text(r, "PYFAMC"), name);
                major = firstNonEmpty(text(r, "ZYDM_DISPLAY", "ZYMC"), major, extractMajorFromName(name));
                Integer parsedYear = intOrNull(text(r, "NJDM", "NJDM_DISPLAY", "XZNJ"));
                if (parsedYear != null) gradeYear = parsedYear;
                studyType = inferStudyType(firstNonEmpty(text(r, "XDLXDM_DISPLAY", "FAXZDM_DISPLAY"), studyType), name);
                String xdyq = text(r, "XDYQ");
                notes = firstNonEmpty(xdyq, text(r, "PYMB"), notes);
                BigDecimal rawCredits = decimalOrZero(text(r, "ZSYQXFXSZ", "ZSYQXF", "ZDXF"));
                if (rawCredits.compareTo(BigDecimal.ZERO) > 0) {
                    minCredits = rawCredits;
                } else {
                    BigDecimal extracted = extractTotalCreditsFromText(xdyq);
                    if (extracted.compareTo(BigDecimal.ZERO) > 0) {
                        minCredits = extracted;
                    }
                }
            }
        } catch (Exception e) {
            log.debug("qxpyfacx.do 读取 {} 失败，回退摘要: {}", pyfadm, e.getMessage());
        }

        if (name.isEmpty()) return null;
        if (major.isEmpty()) major = name;

        // 2) 模块树 kzcx.do
        JsonNode treeResp =
                postJwapp(jar, "qxfacx", "/jwpubapp/modules/pyfa/kzcx.do", Map.of("PYFADM", pyfadm));
        List<RawProgramNode> nodes = new ArrayList<>();
        for (JsonNode r : extractRows(treeResp)) {
            String kzh = text(r, "KZH", "WID");
            String kzm = text(r, "KZM");
            if (kzh.isEmpty() || kzm.isEmpty()) continue;
            String parentKzh = text(r, "FKZH");
            if ("-1".equals(parentKzh) || "0".equals(parentKzh)) {
                parentKzh = "";
            }
            double sortOrder = doubleOrDefault(text(r, "PX"), 999.0);
            BigDecimal zsxdxf = decimalOrZero(text(r, "ZSXDXF"));
            BigDecimal kczxf = decimalOrZero(text(r, "KCZXF"));
            BigDecimal nodeCredits =
                    zsxdxf.compareTo(BigDecimal.ZERO) > 0
                            ? zsxdxf
                            : ("01".equals(text(r, "KZLXDM")) && kczxf.compareTo(BigDecimal.ZERO) > 0
                                    ? kczxf
                                    : BigDecimal.ZERO);
            int minCourses = Math.max(0, intOrDefault(text(r, "ZSXDMS"), 0));
            int minSubgroups = Math.max(0, intOrDefault(text(r, "ZSWCKZS"), 0));
            String courseCategory = text(r, "KCLBDM_DISPLAY");
            String nodeNotes = firstNonEmpty(text(r, "XDYQC"), text(r, "XDYQ"), text(r, "BZ"), "");
            nodes.add(
                    new RawProgramNode(
                            kzh,
                            parentKzh,
                            kzm,
                            sortOrder,
                            nodeCredits,
                            minCourses,
                            minSubgroups,
                            courseCategory,
                            nodeNotes));
        }

        // 3) 全部课程 kzkccxnddz.do
        JsonNode courseResp =
                postJwapp(
                        jar,
                        "qxfacx",
                        "/jwpubapp/modules/pyfa/kzkccxnddz.do",
                        Map.of("PYFADM", pyfadm, "pageSize", "999", "pageNumber", "1"));
        List<RawProgramCourse> courses = new ArrayList<>();
        for (JsonNode r : extractRows(courseResp)) {
            String kzh = text(r, "KZH");
            String courseCode = text(r, "KCH", "KCDM");
            String courseName = text(r, "KCM", "KCMC");
            if (kzh.isEmpty() || courseCode.isEmpty() || courseName.isEmpty()) continue;
            BigDecimal credits = decimalOrZero(text(r, "XF"));
            String dept = firstNonEmpty(text(r, "KKDWDM_DISPLAY"), "未标明院系");
            String cat =
                    firstNonEmpty(
                            text(r, "KCLBDM_DISPLAY"),
                            text(r, "KCXZDM_DISPLAY"),
                            inferCategoryFromCode(courseCode));
            String nature = text(r, "KCXZDM_DISPLAY");
            String by1 = text(r, "BY1_DISPLAY");
            boolean required =
                    nature.contains("必修")
                            || nature.contains("核心")
                            || by1.contains("准入")
                            || by1.contains("准出");
            courses.add(new RawProgramCourse(kzh, courseCode, courseName, credits, dept, cat, required));
        }

        return new RawProgramCatalogItem(
                pyfadm, name, major, gradeYear, studyType, minCredits, notes, nodes, courses);
    }

    private static String extractMajorFromName(String name) {
        String cleaned = name.replaceFirst("^\\d{4}级", "");
        cleaned =
                cleaned.replaceAll("(本科|主修|辅修|双学位|培养方案|专业)$", "")
                        .replaceAll("(主修|辅修|双学位)培养方案$", "")
                        .trim();
        return cleaned;
    }

    private static String inferStudyType(String raw, String name) {
        String source = (raw == null ? "" : raw) + " " + (name == null ? "" : name);
        if (source.contains("强基")) return "强基计划";
        if (source.contains("辅修")) return "辅修";
        if (source.contains("双学位")) return "双学位";
        if (source.contains("拔尖")) return "拔尖计划";
        if (raw != null && !raw.isBlank()) return raw.trim();
        return "主修";
    }

    private List<RawOfferingRow> fetchAllOfferings(MemoryCookieJar jar, String termCode) throws Exception {
        int pageSize = 999;
        JsonNode firstPage = queryKcbcxPage(jar, termCode, 1, pageSize);
        List<JsonNode> firstRows = extractRows(firstPage);
        int totalSize = extractTotalSize(firstPage, firstRows.size());

        List<RawOfferingRow> all = new ArrayList<>(Math.max(firstRows.size(), totalSize));
        parseOfferings(firstRows, termCode, all);

        int totalPages = totalSize > 0 ? Math.min(12, (totalSize + pageSize - 1) / pageSize) : (firstRows.size() < pageSize ? 1 : 8);
        if (totalPages > 1) {
            ExecutorService pool = Executors.newFixedThreadPool(props.getCatalogConcurrency());
            try {
                List<CompletableFuture<List<RawOfferingRow>>> futures = new ArrayList<>();
                for (int page = 2; page <= totalPages; page++) {
                    final int p = page;
                    futures.add(
                            CompletableFuture.supplyAsync(
                                    () -> {
                                        try {
                                            JsonNode resp = queryKcbcxPage(jar, termCode, p, pageSize);
                                            List<RawOfferingRow> batch = new ArrayList<>();
                                            parseOfferings(extractRows(resp), termCode, batch);
                                            return batch;
                                        } catch (Exception e) {
                                            log.warn("抓取 kcbcx 第 {} 页失败（已忽略该页）: {}", p, e.getMessage());
                                            return List.of();
                                        }
                                    },
                                    pool));
                }
                for (var f : futures) {
                    all.addAll(f.join());
                }
            } finally {
                pool.shutdownNow();
            }
        }
        return all;
    }

    private void parseOfferings(List<JsonNode> rows, String termCode, List<RawOfferingRow> target) {
        for (JsonNode row : rows) {
            String courseCode = text(row, "KCH", "KCDM");
            String courseName = text(row, "KCM", "KCMC");
            if (courseCode.isEmpty() || courseName.isEmpty()) {
                continue;
            }
            String classCode = firstNonEmpty(text(row, "KXH"), text(row, "JXBMC"), "01");
            String teacher = text(row, "SKJS", "JSXM");
            // 唯一键优先使用 JXBID，绝不用非唯一的 KXH
            String externalKey =
                    firstNonEmpty(
                            text(row, "JXBID"),
                            termCode + ":" + courseCode + ":" + classCode + ":" + teacher);
            int capacity = Math.max(1, intOrDefault(text(row, "KRL", "BKRL"), 50));
            Integer enrolled = intOrNull(text(row, "XKZRS", "YXRS"));
            target.add(
                    new RawOfferingRow(
                            externalKey,
                            courseCode,
                            courseName,
                            classCode,
                            decimalOrZero(text(row, "XF")),
                            teacher,
                            firstNonEmpty(text(row, "XXXQDM_DISPLAY", "XQMC"), "未标明校区"),
                            firstNonEmpty(text(row, "KKDWDM_DISPLAY", "KKXY"), "未标明院系"),
                            firstNonEmpty(text(row, "KCXZDM_DISPLAY", "TXKCLB_DISPLAY", "KCLBDM_DISPLAY"), inferCategoryFromCode(courseCode)),
                            text(row, "YPSJDD", "SKSJDD"),
                            capacity,
                            enrolled));
        }
    }

    private JsonNode queryKcbcxPage(MemoryCookieJar jar, String termCode, int pageNumber, int pageSize) throws Exception {
        String qs =
                "[{\"name\":\"XNXQDM\",\"value\":\""
                        + termCode.replace("\"", "")
                        + "\",\"linkOpt\":\"and\",\"builder\":\"equal\"}]";
        return postJwapp(
                jar,
                "kcbcx",
                "/kcbcx/modules/qxkcb/qxfbkccx.do",
                Map.of(
                        "*json", "1",
                        "querySetting", qs,
                        "pageSize", String.valueOf(pageSize),
                        "pageNumber", String.valueOf(pageNumber)));
    }

    JsonNode postJwapp(MemoryCookieJar jar, String appKey, String path, Map<String, String> form) throws Exception {
        URI uri = URI.create(props.getAppBase() + "/jwapp/sys" + path);
        HttpResponse<String> resp = sendPost(jar, appKey, uri, form);
        if (resp.statusCode() == 403 || resp.statusCode() == 302 || isHtmlError(resp.body())) {
            activateApp(jar, appKey);
            resp = sendPost(jar, appKey, uri, form);
        }
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("HTTP " + resp.statusCode());
        }
        String body = resp.body();
        if (body == null || body.isBlank() || body.contains("统一身份认证")) {
            throw new IllegalStateException("会话失效或返回登录页");
        }
        return mapper.readTree(body);
    }

    /** 通过 appShow 或子应用入口页刷新 _WEU，解决跨子应用 HTTP 403。 */
    public void activateApp(MemoryCookieJar jar, String appKey) {
        List<String> appIds = discoverAppIds(jar, appKey);
        for (String appId : appIds) {
            URI startUri =
                    URI.create(
                            props.getPortalBase()
                                    + "/appShow?appId="
                                    + URLEncoder.encode(appId, StandardCharsets.UTF_8));
            URI landed = followAppRedirects(jar, startUri);
            if (landed != null && landed.toString().contains("/jwapp/sys/" + appKey + "/")) {
                log.info("appShow 成功激活 {} (appId={})", appKey, appId);
                return;
            }
        }
        followAppRedirects(
                jar, URI.create(props.getAppBase() + "/jwapp/sys/" + appKey + "/*default/index.do"));
    }

    private URI followAppRedirects(MemoryCookieJar jar, URI startUri) {
        try {
            URI current = startUri;
            for (int hop = 0; hop < 8; hop++) {
                if (!jar.isHostAllowed(current.getHost())) {
                    break;
                }
                HttpRequest.Builder req =
                        HttpRequest.newBuilder(current)
                                .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                                .header("User-Agent", USER_AGENT)
                                .GET();
                String cookie = jar.cookieHeaderFor(current);
                if (!cookie.isEmpty()) {
                    req.header("Cookie", cookie);
                }
                HttpResponse<String> resp =
                        http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                jar.ingestSetCookieHeaders(current, resp.headers().allValues("set-cookie"));
                if (resp.statusCode() >= 300 && resp.statusCode() < 400) {
                    String location = resp.headers().firstValue("location").orElse("");
                    if (location.isEmpty()) break;
                    current = current.resolve(location);
                } else {
                    return current;
                }
            }
            return current;
        } catch (Exception e) {
            log.debug("appShow 预热 {} 跳过: {}", startUri, e.getMessage());
            return null;
        }
    }

    private List<String> discoverAppIds(MemoryCookieJar jar, String appKey) {
        String known = KNOWN_APP_IDS.get(appKey);
        if (known != null) {
            return List.of(known);
        }
        List<String> keywords =
                "qxfacx".equals(appKey)
                        ? List.of("本-培养方案查询", "培养方案查询", "培养方案")
                        : List.of(appKey);
        var discovered = new java.util.LinkedHashSet<String>();
        for (String keyword : keywords) {
            try {
                URI uri =
                        URI.create(
                                props.getPortalBase()
                                        + "/jsonp/ywtb/searchAppAndService?searchKey="
                                        + URLEncoder.encode(keyword, StandardCharsets.UTF_8));
                if (!jar.isHostAllowed(uri.getHost())) {
                    break;
                }
                HttpRequest.Builder req =
                        HttpRequest.newBuilder(uri)
                                .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                                .header("User-Agent", USER_AGENT)
                                .GET();
                String cookie = jar.cookieHeaderFor(uri);
                if (!cookie.isEmpty()) {
                    req.header("Cookie", cookie);
                }
                HttpResponse<String> resp =
                        http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                jar.ingestSetCookieHeaders(uri, resp.headers().allValues("set-cookie"));
                if (resp.statusCode() == 200) {
                    JsonNode root = mapper.readTree(resp.body());
                    JsonNode appList = root.path("data").path("appList");
                    if (appList.isArray()) {
                        for (JsonNode row : appList) {
                            String id = text(row, "appId", "wid", "id");
                            String appName = text(row, "appName", "name");
                            if (!id.isEmpty()) {
                                log.info("发现大厅应用候选: appName={}, appId={}", appName, id);
                                discovered.add(id);
                            }
                        }
                    }
                    for (JsonNode row : extractRows(root)) {
                        String url = text(row, "openUrl", "appUrl", "url");
                        if (url.contains("/jwapp/sys/" + appKey + "/")) {
                            String id = text(row, "appId", "wid", "id");
                            if (!id.isEmpty()) discovered.add(id);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if ("qxfacx".equals(appKey)) {
            discovered.add("7168614501014214");
        }
        return new ArrayList<>(discovered);
    }

    private HttpResponse<String> sendPost(
            MemoryCookieJar jar, String appKey, URI uri, Map<String, String> form) throws Exception {
        if (!jar.isHostAllowed(uri.getHost())) {
            throw new IllegalArgumentException("禁止访问非白名单主机: " + uri.getHost());
        }
        StringBuilder body = new StringBuilder();
        for (var entry : form.entrySet()) {
            if (!body.isEmpty()) body.append('&');
            body.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        HttpRequest.Builder req =
                HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofMillis(props.getReadTimeoutMs()))
                        .header("User-Agent", USER_AGENT)
                        .header("Origin", props.getAppBase())
                        .header("Referer", props.getAppBase() + "/jwapp/sys/" + appKey + "/*default/index.do")
                        .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .header("Accept", "application/json, text/javascript, */*; q=0.01")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        String cookie = jar.cookieHeaderFor(uri);
        if (!cookie.isEmpty()) {
            req.header("Cookie", cookie);
        }
        HttpResponse<String> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        jar.ingestSetCookieHeaders(uri, resp.headers().allValues("set-cookie"));
        return resp;
    }

    static List<JsonNode> extractRows(JsonNode root) {
        if (root == null || root.isMissingNode() || root.isNull()) {
            return List.of();
        }
        if (root.isArray()) {
            List<JsonNode> list = new ArrayList<>();
            root.forEach(list::add);
            return list;
        }
        JsonNode datas = root.get("datas");
        if (datas != null && datas.isObject()) {
            for (var entry : datas.properties()) {
                JsonNode val = entry.getValue();
                if (val != null && val.isObject() && val.has("rows") && val.get("rows").isArray()) {
                    List<JsonNode> list = new ArrayList<>();
                    val.get("rows").forEach(list::add);
                    return list;
                }
            }
            if (datas.has("rows") && datas.get("rows").isArray()) {
                List<JsonNode> list = new ArrayList<>();
                datas.get("rows").forEach(list::add);
                return list;
            }
        }
        if (root.has("rows") && root.get("rows").isArray()) {
            List<JsonNode> list = new ArrayList<>();
            root.get("rows").forEach(list::add);
            return list;
        }
        return List.of();
    }

    private static int extractTotalSize(JsonNode root, int fallback) {
        if (root == null) return fallback;
        JsonNode datas = root.get("datas");
        if (datas != null && datas.isObject()) {
            for (var entry : datas.properties()) {
                JsonNode val = entry.getValue();
                if (val != null && val.has("totalSize")) {
                    return val.get("totalSize").asInt(fallback);
                }
            }
        }
        return fallback;
    }

    static boolean determinePassed(String sfjg, BigDecimal numericScore, String rawScore) {
        if (sfjg != null && !sfjg.isBlank()) {
            String trimmed = sfjg.trim();
            if ("1".equals(trimmed) || "是".equals(trimmed) || "true".equalsIgnoreCase(trimmed)) {
                return true;
            }
            if ("0".equals(trimmed) || "否".equals(trimmed) || "false".equalsIgnoreCase(trimmed)) {
                return false;
            }
        }
        if (numericScore != null) {
            return numericScore.compareTo(BigDecimal.valueOf(60)) >= 0;
        }
        if (rawScore != null && !rawScore.isBlank()) {
            String u = rawScore.trim().toUpperCase(Locale.ROOT);
            if (u.contains("不及格") || u.contains("不通过") || u.equals("F") || u.equals("NP") || u.contains("缺考")) {
                return false;
            }
            return u.contains("通过")
                    || u.contains("及格")
                    || u.contains("优")
                    || u.contains("良")
                    || u.contains("中")
                    || u.equals("P")
                    || u.startsWith("A")
                    || u.startsWith("B")
                    || u.startsWith("C")
                    || u.startsWith("D");
        }
        return false;
    }

    public static String inferCategoryFromCode(String code) {
        if (code == null) return "其他";
        if (code.startsWith("000")) return "通修";
        if (code.startsWith("002") || code.startsWith("003") || code.startsWith("004") || code.startsWith("006")) {
            return "通识";
        }
        if (code.startsWith("2500")) return "学科专业";
        if (code.startsWith("2501")) return "多元发展";
        return "其他";
    }

    public static String inferDepartmentFromCode(String code) {
        if (code == null) return "未标明院系";
        if (code.startsWith("0002")) return "大学外语部";
        if (code.startsWith("0004")) return "体育部";
        return "未标明院系";
    }

    static String nextTermCode(String termCode) {
        if (termCode == null) return "";
        Matcher m = TERM_CODE_PATTERN.matcher(termCode.trim());
        if (!m.matches()) return "";
        int start = Integer.parseInt(m.group(1));
        int end = Integer.parseInt(m.group(2));
        int half = Integer.parseInt(m.group(3));
        if (half == 1) {
            return start + "-" + end + "-2";
        }
        return (start + 1) + "-" + (start + 2) + "-1";
    }

    private static String inferLatestTerm(List<RawTranscriptRow> transcript) {
        return transcript.stream()
                .map(RawTranscriptRow::termCode)
                .filter(s -> s != null && !s.isBlank())
                .max(String::compareTo)
                .orElse("2026-2027-1");
    }

    private static boolean isHtmlError(String body) {
        return body != null && (body.startsWith("<!DOCTYPE") || body.startsWith("<html") || body.contains("<title>403"));
    }

    private static String text(JsonNode node, String... keys) {
        if (node == null) return "";
        for (String key : keys) {
            JsonNode v = node.get(key);
            if (v != null && !v.isNull()) {
                String s = v.asString("").trim();
                if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) {
                    return s;
                }
            }
        }
        return "";
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return "";
    }

    private static BigDecimal decimalOrZero(String s) {
        if (s == null || s.isBlank()) return BigDecimal.ZERO;
        try {
            return new BigDecimal(s.replaceAll("[^0-9.-]", ""));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private static BigDecimal parseNumericScore(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            BigDecimal bd = new BigDecimal(s.trim());
            if (bd.compareTo(BigDecimal.ZERO) >= 0 && bd.compareTo(BigDecimal.valueOf(100)) <= 0) {
                return bd;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static Integer intOrNull(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Integer.parseInt(s.replaceAll("[^0-9-]", ""));
        } catch (Exception e) {
            return null;
        }
    }

    private static int intOrDefault(String s, int fallback) {
        Integer v = intOrNull(s);
        return v == null ? fallback : v;
    }

    private static double doubleOrDefault(String s, double fallback) {
        if (s == null || s.isBlank()) return fallback;
        try {
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static final Pattern TOTAL_CREDITS_PATTERN =
            Pattern.compile("(?:应修总学分|总学分|毕业总学分)[：:为\\s]*(\\d+(?:\\.\\d+)?)");

    private static BigDecimal extractTotalCreditsFromText(String text) {
        if (text == null || text.isBlank()) return BigDecimal.ZERO;
        Matcher m = TOTAL_CREDITS_PATTERN.matcher(text);
        if (m.find()) {
            return decimalOrZero(m.group(1));
        }
        return BigDecimal.ZERO;
    }

    private static List<String> splitKeywords(String keyword) {
        if (keyword == null || keyword.isBlank()) return List.of();
        List<String> out = new ArrayList<>();
        for (String part : keyword.split("[,，、;；\\s]+")) {
            String trimmed = part.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) out.add(trimmed);
        }
        return out;
    }

    private static boolean matchesKeywords(
            List<String> keywords, String name, String major, String code) {
        if (keywords.isEmpty()) return true;
        String hay = (name + " " + major + " " + code).toLowerCase(Locale.ROOT);
        for (String kw : keywords) {
            if (hay.contains(kw)) return true;
        }
        return false;
    }

    private static boolean isNonMajorProgram(String studyType, String name) {
        String s = studyType == null ? "" : studyType;
        String n = name == null ? "" : name;
        return s.contains("辅修")
                || s.contains("双学位")
                || n.contains("辅修")
                || n.contains("双学位")
                || n.contains("微专业")
                || n.contains("第二专业")
                || n.contains("二专业");
    }

    private static String safeReason(Exception e) {
        String msg = e.getMessage();
        return msg == null || msg.isBlank() ? e.getClass().getSimpleName() : msg;
    }
}
