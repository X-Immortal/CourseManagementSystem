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
        var matches = mapper.search(student, search, categoryCourseIds);
        return new Page(entries(student, search.termId(), matches.getRecords()), matches.getTotal());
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
            return new RecommendationResponse(List.of(), List.of());
        }

        Map<Long, ProgressModels.CategoryProgress> openGraduationById = new LinkedHashMap<>();
        Map<Long, ProgressModels.CategoryProgress> openAnyById = new LinkedHashMap<>();
        Map<Long, ProgressModels.CourseLine> requiredMissingByCourse = new LinkedHashMap<>();
        Map<Long, String> requiredCategoryPath = new HashMap<>();

        for (var cat : overview.categories()) {
            boolean open =
                    cat.status() == ProgressModels.NodeStatus.IN_PROGRESS
                            && (cat.counts().remainingCredits().compareTo(BigDecimal.ZERO) > 0
                                    || cat.counts().remainingCourses() > 0
                                    || !cat.actionableMissing().isEmpty());
            if (!open) continue;
            openAnyById.put(cat.id(), cat);
            boolean isGrad = !"ADVISORY".equalsIgnoreCase(cat.requirementLevel());
            if (isGrad) {
                openGraduationById.put(cat.id(), cat);
                for (var line : cat.actionableMissing()) {
                    requiredMissingByCourse.putIfAbsent(line.courseId(), line);
                    requiredCategoryPath.putIfAbsent(line.courseId(), cat.path());
                }
            }
        }

        // 查询本学期开放的无冲突、未满候选班（最多取 100 条用于确定性筛选与排序）
        var searchQuery =
                new Search(
                        term, null, null, null, null, null, null, null, null, null, null, null,
                        null, null, null, true, true, 1, 100);
        var availableEntries = entries(student, term, mapper.search(student, searchQuery, null).getRecords());

        Set<Long> alreadyRecommendedCourseIds = new HashSet<>();
        List<RecommendationItem> candidates = new ArrayList<>();

        for (var entry : availableEntries) {
            var sec = entry.section();
            if (sec.source() != null) continue; // 本学期已在修
            boolean passedBefore = entry.priorStudies().stream().anyMatch(PriorStudy::passed);
            if (passedBefore) continue;
            boolean blockedByRule =
                    entry.check().addBlocks().stream()
                            .anyMatch(
                                    r ->
                                            r.kind() == ReasonKind.CONFLICT
                                                    || r.kind() == ReasonKind.FULL
                                                    || r.kind() == ReasonKind.SAME_COURSE
                                                    || r.kind() == ReasonKind.MAJOR
                                                    || r.kind() == ReasonKind.ENTRY_YEAR);
            if (blockedByRule) continue;

            // 筛选对尚缺培养节点有明确归属的路径
            List<ProgressModels.CategoryProgress> hitOpenGrad = new ArrayList<>();
            List<ProgressModels.CategoryProgress> hitOpenAny = new ArrayList<>();
            BigDecimal bestCredits = sec.credits();

            for (var attr : entry.attributions()) {
                var gradCat = openGraduationById.get(attr.categoryId());
                if (gradCat != null) hitOpenGrad.add(gradCat);
                var anyCat = openAnyById.get(attr.categoryId());
                if (anyCat != null) {
                    hitOpenAny.add(anyCat);
                    if (attr.recognizedCredits() != null && attr.recognizedCredits().compareTo(BigDecimal.ZERO) > 0) {
                        bestCredits = attr.recognizedCredits();
                    }
                }
            }

            boolean isRequiredMissing = requiredMissingByCourse.containsKey(sec.courseId());
            if (!isRequiredMissing && hitOpenAny.isEmpty()) {
                continue;
            }
            // 同课程优先展示第一个无冲突教学班
            if (!alreadyRecommendedCourseIds.add(sec.courseId())) {
                continue;
            }

            RecommendationGroup group;
            String groupLabel;
            List<String> matchedPaths;
            String primaryGapText;

            if (isRequiredMissing) {
                group = RecommendationGroup.REQUIRED_GAP;
                groupLabel = "毕业必达缺口";
                String reqPath = requiredCategoryPath.getOrDefault(sec.courseId(), "毕业必选");
                matchedPaths = List.of(reqPath);
                primaryGapText = reqPath + " 必选课尚未修读";
            } else if (!hitOpenGrad.isEmpty()) {
                group = RecommendationGroup.SUGGESTED;
                groupLabel = "方案建议补足";
                matchedPaths = hitOpenGrad.stream().map(ProgressModels.CategoryProgress::path).distinct().toList();
                var first = hitOpenGrad.getFirst();
                primaryGapText =
                        first.name()
                                + "尚缺 "
                                + first.counts().remainingCredits().stripTrailingZeros().toPlainString()
                                + " 学分";
            } else {
                group = RecommendationGroup.ELECTIVE;
                groupLabel = "可选拓展";
                matchedPaths = hitOpenAny.stream().map(ProgressModels.CategoryProgress::path).distinct().toList();
                var first = hitOpenAny.getFirst();
                primaryGapText =
                        first.name()
                                + "可继续补足（尚缺 "
                                + first.counts().remainingCredits().stripTrailingZeros().toPlainString()
                                + " 学分）";
            }

            int remainingSeats = Math.max(0, sec.capacity() - sec.occupied());
            String reason =
                    primaryGapText
                            + " · "
                            + sec.classCode()
                            + " 班与当前课表无冲突 · 快照余量 "
                            + remainingSeats
                            + "/"
                            + sec.capacity()
                            + " · 通过后预计计入 "
                            + bestCredits.stripTrailingZeros().toPlainString()
                            + " 学分";
            candidates.add(new RecommendationItem(entry, group, groupLabel, reason, matchedPaths));
        }

        candidates.sort(
                Comparator.comparingInt((RecommendationItem item) -> item.group().ordinal())
                        .thenComparing(item -> -item.matchedGapPaths().size())
                        .thenComparing(item -> item.entry().section().code())
                        .thenComparing(item -> item.entry().section().classCode()));

        List<RecommendationItem> limited = candidates.size() > 18 ? candidates.subList(0, 18) : candidates;

        // 统计本学期有班但全被冲突或已满阻塞的必选缺口课程
        List<UnavailableGap> unavailable = new ArrayList<>();
        for (var reqEntry : requiredMissingByCourse.entrySet()) {
            long courseId = reqEntry.getKey();
            if (alreadyRecommendedCourseIds.contains(courseId)) continue;
            var line = reqEntry.getValue();
            if (line.offeringStatus() != ProgressModels.OfferingStatus.OFFERED_CURRENT_TERM) continue;

            var allSectionsQuery =
                    new Search(
                            term, null, null, null, null, null, null, null, null, courseId, null,
                            null, null, null, null, false, false, 1, 20);
            var allForCourse = entries(student, term, mapper.search(student, allSectionsQuery, null).getRecords());
            if (allForCourse.isEmpty()) continue;

            long conflictCount =
                    allForCourse.stream()
                            .filter(
                                    e ->
                                            e.check().addBlocks().stream()
                                                    .anyMatch(r -> r.kind() == ReasonKind.CONFLICT))
                            .count();
            long fullCount =
                    allForCourse.stream()
                            .filter(
                                    e ->
                                            e.check().addBlocks().stream()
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
                            "本学期共 " + allForCourse.size() + " 个班：" + String.join("，", parts)));
        }

        return new RecommendationResponse(limited, unavailable);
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
