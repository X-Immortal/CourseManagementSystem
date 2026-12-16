package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.academic.AcademicLocks;
import edu.course.progress.ProgressModels;
import edu.course.progress.ProgressService;
import edu.course.shared.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
class StudentEnrollment {
    private final EnrollmentMapper mapper;
    private final AcademicLocks locks;
    private final AuditTrail audit;
    private final ProgressService progress;

    StudentEnrollment(
            EnrollmentMapper mapper,
            AcademicLocks locks,
            AuditTrail audit,
            ProgressService progress) {
        this.mapper = mapper;
        this.locks = locks;
        this.audit = audit;
        this.progress = progress;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public FilterOptions filterOptions(long term) {
        return new FilterOptions(
                mapper.campuses(term), mapper.departments(term), mapper.categories(term));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page search(long student, Search search) {
        List<Long> categoryCourseIds = null;
        if (search.categoryId() != null) {
            categoryCourseIds = progress.gapCourseIds(student, search.termId(), search.categoryId());
        }
        var allSections =
                mapper.searchAllSections(
                        student, new EnrollmentMapper.SearchFilter(search, categoryCourseIds));
        Map<String, Integer> tabCounts = emptyTabCounts();
        SectionTab requestedTab = search.parsedTab();
        SectionSubTab requestedSubTab = search.parsedSubTab();
        Map<String, Integer> subTabCounts = emptySubTabCounts(requestedTab);

        if (allSections.isEmpty()) {
            String resolvedTab = requestedTab == null ? null : requestedTab.name();
            String resolvedSubTab = requestedSubTab == null ? null : requestedSubTab.name();
            if (requestedTab == null && search.categoryId() != null) {
                var overview = progress.overview(student, search.termId());
                var route = resolveCategoryRoute(overview, search.categoryId());
                if (route != null) {
                    resolvedTab = route.tab().name();
                    resolvedSubTab = route.subTab() == null ? null : route.subTab().name();
                }
            }
            return new Page(List.of(), 0, tabCounts, subTabCounts, resolvedTab, resolvedSubTab);
        }

        var ids = allSections.stream().map(Section::id).toList();
        var courseIds = allSections.stream().map(Section::courseId).distinct().toList();
        var alerts = alertsBySection(student, ids);
        var prior = priorStudiesByCourse(student, search.termId(), courseIds);
        var attributions = progress.attributions(student, courseIds);
        var profile = mapper.profile(student);
        var refs = mapper.references(student, search.termId());
        var officialSections = mapper.official(student, search.termId());
        var overview = progress.overview(student, search.termId());
        var degradedPlan = SectionClassifier.isDegradedPlan(overview);
        var now = OffsetDateTime.now();

        List<SectionRanker.Candidate> filtered = new ArrayList<>();
        SectionClassifier.Classification firstClassification = null;

        for (var s : allSections) {
            var attrs = attributions.getOrDefault(s.courseId(), List.of());
            var cls = SectionClassifier.classify(s, profile, attrs, degradedPlan);
            if (firstClassification == null) firstClassification = cls;

            for (var t : cls.tabs()) {
                tabCounts.merge(t.name(), 1, Integer::sum);
            }
            if (requestedTab != null && cls.tabs().contains(requestedTab)) {
                var st = cls.subTabFor(requestedTab);
                if (st != null) {
                    subTabCounts.merge(st.name(), 1, Integer::sum);
                }
            }

            if (requestedTab != null && !cls.matches(requestedTab, requestedSubTab)) {
                continue;
            }

            var history = prior.getOrDefault(s.courseId(), List.of());
            var check =
                    EnrollmentRules.check(
                            s, profile, refs, alerts.getOrDefault(s.id(), List.of()), history, now);
            filtered.add(new SectionRanker.Candidate(s, check, history, attrs));
        }

        String resolvedTab = requestedTab == null ? null : requestedTab.name();
        String resolvedSubTab = requestedSubTab == null ? null : requestedSubTab.name();
        if (requestedTab == null && (search.categoryId() != null || search.courseId() != null)) {
            SectionClassifier.TabRoute route =
                    search.categoryId() != null
                            ? resolveCategoryRoute(overview, search.categoryId())
                            : null;
            if (route == null && firstClassification != null) {
                route =
                        new SectionClassifier.TabRoute(
                                firstClassification.primaryTab(),
                                firstClassification.subTabFor(firstClassification.primaryTab()));
            }
            if (route != null) {
                resolvedTab = route.tab().name();
                resolvedSubTab = route.subTab() == null ? null : route.subTab().name();
            }
        }

        long total = filtered.size();
        if (total == 0) {
            return new Page(List.of(), 0, tabCounts, subTabCounts, resolvedTab, resolvedSubTab);
        }

        var rankCtx = SectionRanker.Context.build(profile, officialSections, overview);
        var ranked = SectionRanker.rank(filtered, search.parsedSort(), rankCtx);

        int pageNumber = search.pageNumber();
        int pageSize = search.pageSize();
        int from = (pageNumber - 1) * pageSize;
        if (from >= ranked.size()) {
            return new Page(List.of(), total, tabCounts, subTabCounts, resolvedTab, resolvedSubTab);
        }
        int to = Math.min(from + pageSize, ranked.size());
        var slice = ranked.subList(from, to);

        var pageIds = slice.stream().map(c -> c.section().id()).toList();
        var meetings = meetingsBySection(pageIds);
        var entries =
                slice.stream()
                        .map(
                                c ->
                                        new Entry(
                                                c.section(),
                                                meetings.getOrDefault(c.section().id(), List.of()),
                                                c.check(),
                                                c.priorStudies(),
                                                c.attributions()))
                        .toList();

        return new Page(entries, total, tabCounts, subTabCounts, resolvedTab, resolvedSubTab);
    }

    private static Map<String, Integer> emptyTabCounts() {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (var t : SectionTab.values()) {
            map.put(t.name(), 0);
        }
        return map;
    }

    private static Map<String, Integer> emptySubTabCounts(SectionTab tab) {
        Map<String, Integer> map = new LinkedHashMap<>();
        if (tab == SectionTab.PUBLIC) {
            map.put(SectionSubTab.GENERAL_EDU.name(), 0);
            map.put(SectionSubTab.SCIENCE_LIGHT.name(), 0);
            map.put(SectionSubTab.PUBLIC_ELECTIVE.name(), 0);
        } else if (tab == SectionTab.GENERAL_REQUIRED) {
            map.put(SectionSubTab.MATH.name(), 0);
            map.put(SectionSubTab.ENGLISH.name(), 0);
            map.put(SectionSubTab.POLITICS_MILITARY.name(), 0);
            map.put(SectionSubTab.COMPUTER.name(), 0);
        }
        return map;
    }

    private static SectionClassifier.TabRoute resolveCategoryRoute(
            ProgressModels.Overview overview, Long categoryId) {
        if (overview == null || overview.categories() == null || categoryId == null) return null;
        return overview.categories().stream()
                .filter(c -> c.id() == categoryId)
                .findFirst()
                .map(c -> SectionClassifier.classifyCategory(c.path(), c.name()))
                .orElse(null);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Entry> official(long student, long term) {
        return entries(student, term, mapper.official(student, term));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Entry detail(long student, long section) {
        var target = requireVisible(student, section);
        return entries(student, target.termId(), List.of(target)).getFirst();
    }

    private Section requireVisible(long student, long section) {
        var result = mapper.visible(student, section);
        if (result == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "教学班不存在或未开放查看");
        }
        return result;
    }

    private List<Entry> entries(long student, long term, List<Section> sections) {
        if (sections.isEmpty()) return List.of();
        var ids = sections.stream().map(Section::id).toList();
        var courseIds = sections.stream().map(Section::courseId).distinct().toList();
        var meetings = meetingsBySection(ids);
        var alerts = alertsBySection(student, ids);
        var prior = priorStudiesByCourse(student, term, courseIds);
        var attributions = progress.attributions(student, courseIds);
        var profile = mapper.profile(student);
        var refs = mapper.references(student, term);
        var now = OffsetDateTime.now();
        return sections.stream()
                .map(
                        s -> {
                            var history = prior.getOrDefault(s.courseId(), List.of());
                            return new Entry(
                                    s,
                                    meetings.getOrDefault(s.id(), List.of()),
                                    EnrollmentRules.check(
                                            s,
                                            profile,
                                            refs,
                                            alerts.getOrDefault(s.id(), List.of()),
                                            history,
                                            now),
                                    history,
                                    attributions.getOrDefault(s.courseId(), List.of()));
                        })
                .toList();
    }

    private Map<Long, List<Meeting>> meetingsBySection(List<Long> ids) {
        var result = new HashMap<Long, List<Meeting>>();
        for (var row : mapper.meetings(ids)) {
            result.computeIfAbsent(row.sectionId(), ignored -> new ArrayList<>())
                    .add(
                            new Meeting(
                                    row.meetingId(),
                                    row.weekday(),
                                    row.firstPeriod(),
                                    row.lastPeriod(),
                                    row.weeks() == null ? List.of() : List.of(row.weeks()),
                                    row.room(),
                                    row.changeId()));
        }
        return result;
    }

    private Map<Long, List<ScheduleAlert>> alertsBySection(long student, List<Long> ids) {
        var result = new HashMap<Long, List<ScheduleAlert>>();
        for (var row : mapper.alerts(student, ids)) {
            result.computeIfAbsent(row.sectionId(), ignored -> new ArrayList<>())
                    .add(
                            new ScheduleAlert(
                                    row.kind(),
                                    row.referenceId(),
                                    row.name(),
                                    row.classCode(),
                                    row.source(),
                                    row.campus(),
                                    row.weekday(),
                                    row.firstPeriod(),
                                    row.lastPeriod(),
                                    row.weeks() == null ? List.of() : List.of(row.weeks())));
        }
        return result;
    }

    private Map<Long, List<PriorStudy>> priorStudiesByCourse(
            long student, long term, List<Long> courseIds) {
        var result = new HashMap<Long, List<PriorStudy>>();
        for (var row : mapper.priorStudies(student, term, courseIds)) {
            result.computeIfAbsent(row.courseId(), ignored -> new ArrayList<>())
                    .add(
                            new PriorStudy(
                                    row.termId(),
                                    row.termName(),
                                    row.passed()));
        }
        return result;
    }

    List<Category> gaps(long student, long term) {
        return progress.gaps(student, term).stream()
                .map(g -> new Category(g.id(), g.name()))
                .toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RecommendationResponse recommendations(long student, long term) {
        var overview = progress.overview(student, term);
        if (overview == null || overview.categories() == null) {
            return new RecommendationResponse(List.of(), List.of(), List.of());
        }

        Map<Long, ProgressModels.CategoryProgress> openGraduationById = new LinkedHashMap<>();
        Set<Long> parentWithOpenChild = new HashSet<>();
        Map<Long, ProgressModels.CourseLine> requiredMissingByCourse = new LinkedHashMap<>();
        Map<Long, String> requiredCategoryPath = new HashMap<>();

        for (var cat : overview.categories()) {
            boolean open =
                    cat.status() == ProgressModels.NodeStatus.IN_PROGRESS
                            && (cat.counts().remainingCredits().compareTo(BigDecimal.ZERO) > 0
                                    || cat.counts().remainingCourses() > 0
                                    || !cat.actionableMissing().isEmpty());
            if (!open) continue;
            boolean isGrad = !"ADVISORY".equalsIgnoreCase(cat.requirementLevel());
            if (!isGrad) continue;
            openGraduationById.put(cat.id(), cat);
            if (cat.parentId() != null) {
                parentWithOpenChild.add(cat.parentId());
            }
            for (var line : cat.actionableMissing()) {
                requiredMissingByCourse.putIfAbsent(line.courseId(), line);
                requiredCategoryPath.putIfAbsent(line.courseId(), cat.path());
            }
        }

        if (openGraduationById.isEmpty() && requiredMissingByCourse.isEmpty()) {
            return new RecommendationResponse(List.of(), List.of(), List.of());
        }

        // Full-catalog scan for this term (fixes legacy 100-section truncation)
        var allQuery =
                new Search(
                        term, null, null, null, null, null, null, null, null, null, null, null,
                        null, null, null, false, false, 1, 100, null, null, null);
        var allSections =
                mapper.searchAllSections(
                        student, new EnrollmentMapper.SearchFilter(allQuery, null));
        if (allSections.isEmpty()) {
            return new RecommendationResponse(List.of(), List.of(), List.of());
        }

        var ids = allSections.stream().map(Section::id).toList();
        var courseIds = allSections.stream().map(Section::courseId).distinct().toList();
        var alerts = alertsBySection(student, ids);
        var prior = priorStudiesByCourse(student, term, courseIds);
        var attributions = progress.attributions(student, courseIds);
        var profile = mapper.profile(student);
        var refs = mapper.references(student, term);
        var now = OffsetDateTime.now();

        Map<Long, Set<Long>> availableCoursesByCategory = new HashMap<>();
        Set<Long> directlyAvailableCourseIds = new HashSet<>();
        Map<Long, List<Check>> checksByCourse = new HashMap<>();

        for (var s : allSections) {
            var history = prior.getOrDefault(s.courseId(), List.of());
            var check =
                    EnrollmentRules.check(
                            s, profile, refs, alerts.getOrDefault(s.id(), List.of()), history, now);
            checksByCourse.computeIfAbsent(s.courseId(), ignored -> new ArrayList<>()).add(check);

            boolean passedBefore = history.stream().anyMatch(PriorStudy::passed);
            boolean directlyAvailable =
                    s.source() == null && !passedBefore && check.addBlocks().isEmpty();
            if (!directlyAvailable) continue;

            directlyAvailableCourseIds.add(s.courseId());
            for (var attr : attributions.getOrDefault(s.courseId(), List.of())) {
                if (openGraduationById.containsKey(attr.categoryId())) {
                    availableCoursesByCategory
                            .computeIfAbsent(attr.categoryId(), ignored -> new HashSet<>())
                            .add(s.courseId());
                }
            }
        }

        // Build cross-category gap shortcuts (prefer leaf/concrete open graduation nodes)
        List<GapShortcut> shortcuts = new ArrayList<>();
        Set<String> seenShortcutKeys = new HashSet<>();
        List<ProgressModels.CategoryProgress> sortedOpenNodes =
                openGraduationById.values().stream()
                        .filter(
                                c ->
                                        !parentWithOpenChild.contains(c.id())
                                                || !c.actionableMissing().isEmpty())
                        .sorted(
                                Comparator.comparingInt(
                                                (ProgressModels.CategoryProgress c) ->
                                                        c.actionableMissing().isEmpty() ? 1 : 0)
                                        .thenComparing(
                                                c -> c.counts().remainingCredits(),
                                                Comparator.reverseOrder())
                                        .thenComparingInt(c -> -c.counts().remainingCourses())
                                        .thenComparingLong(ProgressModels.CategoryProgress::id))
                        .toList();

        for (var cat : sortedOpenNodes) {
            int availCount =
                    availableCoursesByCategory.getOrDefault(cat.id(), Set.of()).size();
            int missingReq = cat.actionableMissing().size();
            if (availCount == 0 && missingReq == 0) continue;

            var route = SectionClassifier.classifyCategory(cat.path(), cat.name());
            String tabName = route.tab().name();
            String subTabName = route.subTab() == null ? null : route.subTab().name();
            String dedupKey = tabName + ":" + (subTabName == null ? "" : subTabName) + ":" + cat.id();
            if (!seenShortcutKeys.add(dedupKey)) continue;

            BigDecimal remCredits = cat.counts().remainingCredits();
            String detail;
            if (missingReq > 0) {
                long availReq =
                        cat.actionableMissing().stream()
                                .filter(m -> directlyAvailableCourseIds.contains(m.courseId()))
                                .count();
                detail =
                        "尚缺 "
                                + missingReq
                                + " 门必选"
                                + (availReq > 0
                                        ? "（" + availReq + " 门可选）"
                                        : availCount > 0 ? "（" + availCount + " 门无冲突）" : "（本学期暂不可直选）");
            } else if (remCredits.signum() > 0) {
                detail =
                        "尚缺 "
                                + remCredits.stripTrailingZeros().toPlainString()
                                + " 学分（"
                                + availCount
                                + " 门无冲突）";
            } else {
                detail =
                        "尚缺 "
                                + cat.counts().remainingCourses()
                                + " 门（"
                                + availCount
                                + " 门无冲突）";
            }

            shortcuts.add(
                    new GapShortcut(
                            tabName,
                            subTabName,
                            cat.id(),
                            cat.name(),
                            detail,
                            availCount,
                            missingReq,
                            remCredits));
            if (shortcuts.size() >= 6) break;
        }

        // Build unavailable required-gap alerts (offered this term, but all sections blocked)
        List<UnavailableGap> unavailable = new ArrayList<>();
        for (var reqEntry : requiredMissingByCourse.entrySet()) {
            long courseId = reqEntry.getKey();
            if (directlyAvailableCourseIds.contains(courseId)) continue;
            var line = reqEntry.getValue();
            if (line.offeringStatus() != ProgressModels.OfferingStatus.OFFERED_CURRENT_TERM) continue;

            var checks = checksByCourse.getOrDefault(courseId, List.of());
            if (checks.isEmpty()) continue;

            long conflictCount =
                    checks.stream()
                            .filter(
                                    c ->
                                            c.addBlocks().stream()
                                                    .anyMatch(r -> r.kind() == ReasonKind.CONFLICT))
                            .count();
            long fullCount =
                    checks.stream()
                            .filter(
                                    c ->
                                            c.addBlocks().stream()
                                                    .anyMatch(r -> r.kind() == ReasonKind.FULL))
                            .count();
            List<String> parts = new ArrayList<>();
            if (conflictCount > 0) parts.add(conflictCount + " 个班与当前课表冲突");
            if (fullCount > 0) parts.add(fullCount + " 个班已满");
            if (parts.isEmpty()) parts.add("暂不满足选课资格或未开放");
            unavailable.add(
                    new UnavailableGap(
                            courseId,
                            line.code(),
                            line.name(),
                            requiredCategoryPath.getOrDefault(courseId, "培养方案必选"),
                            "本学期共 " + checks.size() + " 个班：" + String.join("，", parts)));
        }

        return new RecommendationResponse(shortcuts, List.of(), unavailable);
    }

    List<Event> history(long student, long term) {
        return mapper.history(student, term);
    }

    @Transactional
    public Receipt receipt(long student, long section) {
        lock(student, section);
        return currentReceipt(student, section);
    }

    private Receipt currentReceipt(long student, long section) {
        var source = mapper.findActiveSource(student, section);
        return new Receipt(section, source != null, source);
    }

    private void lock(long student, long section) {
        locks.lockTermForSection(section, false);
        locks.lockStudent(student);
        locks.lockSection(section);
    }

    @Transactional
    public void setActive(long student, long section, boolean active) {
        lock(student, section);
        if (currentReceipt(student, section).active() == active) return;
        var s = requireVisible(student, section);
        var check =
                EnrollmentRules.check(
                        s,
                        mapper.profile(student),
                        mapper.references(student, s.termId()),
                        alertsBySection(student, List.of(section))
                                .getOrDefault(section, List.of()),
                        OffsetDateTime.now());
        var blocks = active ? check.addBlocks() : check.dropBlocks();
        if (!blocks.isEmpty())
            throw new DomainException(ErrorCode.CONFLICT, blocks.getFirst().message(), blocks);
        if (active) mapper.enroll(student, section);
        else mapper.dropActive(student, section);
        audit.record(
                student,
                active ? AuditAction.ENROLL : AuditAction.DROP,
                section,
                student,
                (active ? "补选" : "退选") + "「" + s.name() + "」" + s.classCode() + " 班");
    }
}
