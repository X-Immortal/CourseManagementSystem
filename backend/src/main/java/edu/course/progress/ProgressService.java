package edu.course.progress;

import static edu.course.progress.ProgressModels.*;

import edu.course.program.ProgramModels.*;
import edu.course.program.ProgramService;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProgressService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final ProgressMapper mapper;
    private final ProgramService programs;

    public ProgressService(ProgressMapper mapper, ProgramService programs) {
        this.mapper = mapper;
        this.programs = programs;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Overview overview(long student, long term) {
        return evaluate(student, term).overview();
    }

    /**
     * Single-pass progress overview + course attributions for enrollment search/recommendations,
     * avoiding redundant full-table course and plan loads per page turn.
     */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public SearchContext searchContext(long student, long term, Collection<Long> courseIds) {
        var eval = evaluate(student, term);
        Map<Long, List<Attribution>> attrs = Map.of();
        if (eval.plan() != null && courseIds != null && !courseIds.isEmpty()) {
            var index = eval.index();
            var courses = eval.allCourses();
            Map<Long, List<Attribution>> out = new HashMap<>(courseIds.size());
            for (long courseId : courseIds) {
                var course = courses.get(courseId);
                if (course == null) continue;
                var hits =
                        structuralHits(
                                index,
                                course.id(),
                                course.credits(),
                                course.department(),
                                course.category(),
                                null,
                                null,
                                null,
                                0);
                if (!hits.isEmpty()) {
                    out.put(
                            courseId,
                            hits.stream()
                                    .map(
                                            h ->
                                                    new Attribution(
                                                            h.categoryId,
                                                            h.categoryPath,
                                                            h.source,
                                                            h.recognizedCredits,
                                                            h.countsTowardTotal,
                                                            h.ruleNote,
                                                            course.credits()))
                                    .toList());
                }
            }
            attrs = out;
        }
        return new SearchContext(eval.overview(), attrs);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<GapCategory> gaps(long student, long term) {
        var eval = evaluate(student, term);
        return eval.categories().stream()
                .filter(c -> "GRADUATION".equals(c.requirementLevel()))
                .filter(c -> c.status() == NodeStatus.IN_PROGRESS)
                .filter(
                        c ->
                                c.counts().remainingCredits().signum() > 0
                                        || c.counts().remainingCourses() > 0
                                        || !c.actionableMissing().isEmpty())
                .map(c -> new GapCategory(c.id(), c.name()))
                .toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Long> gapCourseIds(long student, long term, long categoryId) {
        var eval = evaluate(student, term);
        var selected =
                eval.categories().stream().filter(c -> c.id() == categoryId).findFirst().orElse(null);
        if (selected == null
                || selected.status() != NodeStatus.IN_PROGRESS
                || "ADVISORY".equals(selected.requirementLevel())) {
            return List.of();
        }
        Set<Long> categoryIds = new HashSet<>();
        categoryIds.add(categoryId);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (var c : eval.categories()) {
                if (c.parentId() != null
                        && categoryIds.contains(c.parentId())
                        && categoryIds.add(c.id())) {
                    changed = true;
                }
            }
        }
        Set<Long> blocked = new HashSet<>(eval.passedCourseIds());
        blocked.addAll(eval.studyingCourseIds());
        Set<Long> candidates = new LinkedHashSet<>();
        for (var c : eval.categories()) {
            if (!categoryIds.contains(c.id())
                    || !"GRADUATION".equals(c.requirementLevel())
                    || c.status() == NodeStatus.SATISFIED
                    || c.status() == NodeStatus.ALTERNATIVE_NOT_NEEDED) continue;
            for (var line : c.courses()) {
                if (!blocked.contains(line.courseId())) candidates.add(line.courseId());
            }
        }
        if (eval.plan() != null) {
            var index = eval.index();
            for (var c : eval.categories()) {
                if (!categoryIds.contains(c.id()) || !"GRADUATION".equals(c.requirementLevel())) continue;
                for (var rule : index.rulesByCategory().getOrDefault(c.id(), List.of())) {
                    for (var course : eval.allCourses().values()) {
                        if (!blocked.contains(course.id()) && ruleMatches(index, rule, course)) {
                            candidates.add(course.id());
                        }
                    }
                }
            }
        }
        return List.copyOf(candidates);
    }

    /** Structural attribution of a course to every requirement node of the student's current plan. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Map<Long, List<Attribution>> attributions(long student, Collection<Long> courseIds) {
        Plan plan = programs.studentPlan(student);
        if (plan == null || courseIds.isEmpty()) return Map.of();
        var courses = mapper.allCourses().stream().collect(Collectors.toMap(ProgressMapper.CourseInfo::id, Function.identity()));
        var index = new PlanIndex(plan, courses);
        Map<Long, List<Attribution>> out = new HashMap<>();
        for (long courseId : courseIds) {
            var course = courses.get(courseId);
            if (course == null) continue;
            var hits = structuralHits(index, course.id(), course.credits(), course.department(), course.category(), null, null, null, 0);
            out.put(
                    courseId,
                    hits.stream()
                            .map(h -> new Attribution(
                                    h.categoryId, h.categoryPath, h.source, h.recognizedCredits,
                                    h.countsTowardTotal, h.ruleNote, course.credits()))
                            .toList());
        }
        return out;
    }

    public boolean categoryBelongsToStudent(long student, long categoryId) {
        Plan plan = programs.studentPlan(student);
        return plan != null && plan.categories().stream().anyMatch(c -> c.id() == categoryId);
    }

    /** Snapshot values that would be recorded if this result were confirmed now. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<Snapshot> snapshotsFor(
            long student,
            long courseId,
            Long manualCategoryId,
            BigDecimal manualCredits,
            String manualRuleNote) {
        Plan plan = programs.studentPlan(student);
        if (plan == null) {
            return List.of(
                    new Snapshot(0, null, null, null, null, "UNMATCHED", null, false, "尚未绑定培养方案"));
        }
        var courses = mapper.allCourses().stream().collect(Collectors.toMap(ProgressMapper.CourseInfo::id, Function.identity()));
        var course = courses.get(courseId);
        if (course == null) {
            return List.of(
                    new Snapshot(0, plan.version().id(), plan.version().code(), null, null, "UNMATCHED", null, false, "课程不存在"));
        }
        var index = new PlanIndex(plan, courses);
        var hits = structuralHits(index, course.id(), course.credits(), course.department(), course.category(), manualCategoryId, manualCredits, manualRuleNote, 0);
        if (hits.isEmpty()) {
            return List.of(
                    new Snapshot(
                            0, plan.version().id(), plan.version().code(), null, null, "UNMATCHED",
                            null, false, "当前培养方案缺少对应规则，需教务核实或人工认定"));
        }
        return hits.stream()
                .map(
                        h ->
                                new Snapshot(
                                        0,
                                        plan.version().id(),
                                        plan.version().code(),
                                        h.categoryId,
                                        h.categoryPath,
                                        h.source,
                                        h.recognizedCredits,
                                        h.countsTowardTotal,
                                        h.ruleNote))
                .toList();
    }

    private Evaluation evaluate(long student, long term) {
        if (!mapper.termExists(term)) {
            throw new DomainException(ErrorCode.NOT_FOUND, "学期不存在");
        }
        Plan plan = programs.studentPlan(student);
        List<ProgressMapper.ConfirmedRow> rows = mapper.confirmed(student, term);
        List<Studying> studying = mapper.studying(student, term);
        Map<Long, List<Snapshot>> snapshotsByResult = new HashMap<>();
        for (var row : mapper.snapshots(student)) {
            snapshotsByResult
                    .computeIfAbsent(row.resultId(), ignored -> new ArrayList<>())
                    .add(
                            new Snapshot(
                                    row.id(),
                                    row.versionId(),
                                    row.versionCode(),
                                    row.categoryId(),
                                    row.categoryPath(),
                                    row.matchSource(),
                                    row.recognizedCredits(),
                                    row.countsTowardTotal(),
                                    row.ruleNote()));
        }

        Map<Long, ProgressMapper.CourseInfo> allCourses =
                mapper.allCourses().stream()
                        .collect(Collectors.toMap(ProgressMapper.CourseInfo::id, Function.identity()));
        PlanIndex index = plan == null ? null : new PlanIndex(plan, allCourses);

        LinkedHashMap<Long, Integer> passes = new LinkedHashMap<>();
        List<RecordWork> works = new ArrayList<>();
        for (var row : rows) {
            int passNo = 0;
            if (row.passed()) {
                passNo = passes.merge(row.courseId(), 1, Integer::sum);
            }
            List<Hit> hits =
                    plan == null || !row.passed()
                            ? List.of()
                            : structuralHits(
                                    index, row.courseId(), row.catalogCredits(), row.courseDepartment(),
                                    row.courseCategory(), row.manualCategoryId(), row.manualCredits(),
                                    row.manualRuleNote(), row.id());
            works.add(new RecordWork(row, passNo, hits));
        }

        if (index != null) allocateCaps(works, index);

        Map<Long, List<Hit>> firstPassHitsByCategory = new HashMap<>();
        Set<Long> firstPassPassedCourseIds = new HashSet<>();
        Set<Long> studyingCourseIds =
                studying.stream().map(Studying::courseId).collect(Collectors.toSet());
        List<Confirmed> confirmed = new ArrayList<>();
        BigDecimal completedCredits = ZERO;
        int completedCourses = 0;
        int pendingRecognition = 0;

        for (var work : works) {
            var row = work.row;
            boolean repeatable = work.hits.stream().anyMatch(h -> isRepeatableHit(h, index));
            var gradHits =
                    work.hits.stream()
                            .filter(h -> h.requirementLevel == RequirementLevel.GRADUATION)
                            .filter(h -> work.passNo == 1 || isRepeatableHit(h, index))
                            .toList();
            Hit contributing = gradHits.stream().filter(h -> !h.capped && h.countsTowardTotal).findFirst().orElse(null);
            ContributionStatus status;
            if (!row.passed()) status = ContributionStatus.FAILED;
            else if (work.passNo > 1 && !repeatable) status = ContributionStatus.REPEAT;
            else if (contributing != null) status = ContributionStatus.COUNTED;
            else if (!gradHits.isEmpty()
                    && gradHits.stream().anyMatch(h -> h.countsTowardTotal)
                    && gradHits.stream().anyMatch(h -> h.capped)) status = ContributionStatus.CAP_REACHED;
            else if (!work.hits.isEmpty()) status = ContributionStatus.CONDITION_ONLY;
            else status = ContributionStatus.UNMATCHED_RULE;

            if (status == ContributionStatus.UNMATCHED_RULE) pendingRecognition++;
            BigDecimal contribution =
                    status == ContributionStatus.COUNTED && contributing != null
                            ? contributing.recognizedCredits
                            : ZERO;
            if (status == ContributionStatus.COUNTED) {
                completedCredits = completedCredits.add(contribution);
                completedCourses++;
            }
            Hit display =
                    contributing != null
                            ? contributing
                            : gradHits.stream().findFirst().orElse(work.hits.stream().findFirst().orElse(null));
            BigDecimal recognized = row.passed() && display != null ? display.recognizedCredits : null;

            if (row.passed() && (work.passNo == 1 || repeatable)) {
                firstPassPassedCourseIds.add(row.courseId());
                for (var hit : work.hits) {
                    if (work.passNo == 1 || isRepeatableHit(hit, index)) {
                        firstPassHitsByCategory
                                .computeIfAbsent(hit.categoryId, ignored -> new ArrayList<>())
                                .add(hit);
                    }
                }
            }

            var matched =
                    work.hits.stream()
                            .map(
                                    h ->
                                            new MatchedCategory(
                                                    h.categoryId,
                                                    h.categoryPath,
                                                    h.source,
                                                    h.recognizedCredits,
                                                    h.countsTowardTotal,
                                                    h.capped,
                                                    h.ruleNote))
                            .toList();
            confirmed.add(
                    new Confirmed(
                            row.id(),
                            row.courseId(),
                            row.courseCode(),
                            row.courseName(),
                            row.termName(),
                            row.classCode(),
                            row.score(),
                            row.gradeLabel(),
                            row.passed(),
                            row.catalogCredits(),
                            recognized,
                            contribution,
                            status,
                            matched,
                            snapshotsByResult.getOrDefault(row.id(), List.of()),
                            row.versionCode(),
                            row.categoryId(),
                            row.categoryPath(),
                            row.ruleNote(),
                            row.pendingReason(),
                            row.confirmedName(),
                            row.confirmedAt()));
        }
        // Display the most recent attempts first, consistent with the previous progress response.
        Collections.reverse(confirmed);

        int pendingConfirmation = (int) studying.stream().filter(Studying::pendingConfirmation).count();
        BigDecimal studyingCredits = studying.stream().map(Studying::credits).reduce(ZERO, BigDecimal::add);
        if (plan == null) {
            var counts = new Counts(ZERO, 0, studyingCredits, studying.size(), ZERO, 0);
            return new Evaluation(
                    null, null, counts, List.of(), confirmed, studying, pendingRecognition,
                    pendingConfirmation, firstPassPassedCourseIds, studyingCourseIds, allCourses);
        }

        Map<Long, Node> nodes = new LinkedHashMap<>();
        Map<Long, List<Category>> childCats = new HashMap<>();
        for (var category : plan.categories()) {
            nodes.put(category.id(), new Node(category));
            childCats.computeIfAbsent(category.parentId(), ignored -> new ArrayList<>()).add(category);
        }
        for (var category : plan.categories()) {
            var node = nodes.get(category.id());
            if (category.parentId() != null) {
                node.parent = nodes.get(category.parentId());
                node.parent.children.add(node);
            }
        }
        Map<Long, List<PoolCourse>> poolByCategory =
                plan.pool().stream().collect(Collectors.groupingBy(PoolCourse::categoryId));
        Map<Long, List<MatchRule>> rulesByCategory =
                plan.rules().stream().collect(Collectors.groupingBy(MatchRule::categoryId));
        var offeringRows = mapper.offeringTerms();
        LocalDate termStart = mapper.termStartsOn(term);
        Map<Long, CourseOffering> offerings =
                offeringInfo(offeringRows, term, termStart, allCourses);
        for (var node : nodes.values()) {
            node.pool = poolByCategory.getOrDefault(node.category.id(), List.of());
            node.rules = rulesByCategory.getOrDefault(node.category.id(), List.of());
        }
        Map<Long, Studying> studyingByCourse =
                studying.stream().collect(Collectors.toMap(Studying::courseId, Function.identity(), (a, b) -> a));

        // Bottom-up: raw satisfaction, earned credits and gap sizes.
        for (var node : nodes.values()) {
            if (node.parent == null) summarize(node, firstPassHitsByCategory, firstPassPassedCourseIds, studyingByCourse);
        }
        // Top-down: mark inferior CHOOSE_K branches as already satisfied by another path.
        for (var node : nodes.values()) {
            if (node.parent == null) markAlternatives(node);
        }
        for (var node : nodes.values()) {
            node.status = node.alternative ? NodeStatus.ALTERNATIVE_NOT_NEEDED
                    : node.rawSatisfied ? NodeStatus.SATISFIED : NodeStatus.IN_PROGRESS;
        }

        List<CategoryProgress> progress = new ArrayList<>();
        for (var category : plan.categories()) {
            var node = nodes.get(category.id());
            var lines = courseLines(node, firstPassHitsByCategory, firstPassPassedCourseIds, studyingByCourse, offerings, allCourses);
            List<CourseLine> missing = new ArrayList<>();
            List<CourseLine> inStudy = new ArrayList<>();
            List<CourseLine> actionable = new ArrayList<>();
            if (!node.alternative) {
                for (var line : lines) {
                    PoolCourse pool = null;
                    for (var p : node.pool) if (p.courseId() == line.courseId()) pool = p;
                    if (pool == null || !pool.required() || "PASSED".equals(line.status())) continue;
                    missing.add(line);
                    if ("STUDYING".equals(line.status())) inStudy.add(line);
                    else if ("NOT_TAKEN".equals(line.status())) actionable.add(line);
                }
            }
            var counts =
                    new Counts(
                            node.earnedCredits,
                            node.passedCount,
                            node.studyingCredits,
                            node.studyingCount,
                            node.alternative ? ZERO : node.remainingCredits,
                            node.alternative ? 0 : node.remainingCourses);
            BigDecimal poolCredits = ZERO;
            int poolCourses = 0;
            for (var descendant : subtree(node)) {
                for (var p : descendant.pool) {
                    poolCredits = poolCredits.add(p.recognizedCredits());
                    poolCourses++;
                }
            }
            progress.add(
                    new CategoryProgress(
                            category.id(),
                            category.parentId(),
                            category.name(),
                            category.path(),
                            category.depth(),
                            category.minCredits(),
                            category.minCourses(),
                            category.notes(),
                            category.choiceMode().name(),
                            category.minSubgroups(),
                            category.requirementLevel().name(),
                            poolCredits,
                            poolCourses,
                            counts,
                            lines,
                            missing,
                            inStudy,
                            actionable,
                            node.status,
                            node.satisfiedBy));
        }

        BigDecimal remainingCredits =
                plan.version().minCredits().subtract(completedCredits).max(ZERO);
        int remainingCourses =
                progress.stream()
                        .filter(c -> c.parentId() == null && "GRADUATION".equals(c.requirementLevel()))
                        .mapToInt(c -> c.counts().remainingCourses())
                        .sum();
        var counts =
                new Counts(
                        completedCredits,
                        completedCourses,
                        studyingCredits,
                        studying.size(),
                        remainingCredits,
                        remainingCourses);
        return new Evaluation(
                plan, index, counts, progress, confirmed, studying, pendingRecognition,
                pendingConfirmation, firstPassPassedCourseIds, studyingCourseIds, allCourses);
    }

    private void allocateCaps(List<RecordWork> works, PlanIndex index) {
        Map<Long, Integer> usedCourses = new HashMap<>();
        Map<Long, BigDecimal> usedCredits = new HashMap<>();
        for (var work : works) {
            if (!work.row.passed()) continue;
            for (var hit : work.hits) {
                if (work.passNo > 1 && !isRepeatableHit(hit, index)) continue;
                if (hit.ruleId == null) continue;
                MatchRule rule = index.ruleById().get(hit.ruleId);
                int count = usedCourses.getOrDefault(rule.id(), 0);
                BigDecimal credits = usedCredits.getOrDefault(rule.id(), ZERO);
                boolean capped =
                        (rule.maxCourses() != null && count >= rule.maxCourses())
                                || (rule.maxCredits() != null
                                        && credits.add(hit.recognizedCredits).compareTo(rule.maxCredits()) > 0);
                if (capped) {
                    hit.capped = true;
                } else {
                    usedCourses.put(rule.id(), count + 1);
                    usedCredits.put(rule.id(), credits.add(hit.recognizedCredits));
                }
            }
        }
    }

    private void summarize(
            Node node,
            Map<Long, List<Hit>> hitsByCategory,
            Set<Long> passedCourseIds,
            Map<Long, Studying> studyingByCourse) {
        for (var child : node.children) summarize(child, hitsByCategory, passedCourseIds, studyingByCourse);
        LinkedHashMap<Long, BigDecimal> values = new LinkedHashMap<>();
        for (var hit : hitsByCategory.getOrDefault(node.category.id(), List.of())) {
            if (hit.capped) continue;
            values.merge(hit.resultId, hit.recognizedCredits, BigDecimal::max);
        }
        for (var child : node.children) {
            if (child.category.requirementLevel() != RequirementLevel.GRADUATION) continue;
            for (var entry : child.scopeValues.entrySet()) {
                values.merge(entry.getKey(), entry.getValue(), BigDecimal::max);
            }
        }
        node.scopeValues = values;
        node.earnedCredits = values.values().stream().reduce(ZERO, BigDecimal::add);
        node.passedCount = values.size();
        for (var pool : node.pool) {
            if (pool.required() && !passedCourseIds.contains(pool.courseId())) {
                node.missingRequired.add(pool);
            }
        }
        // Studying credits in this node's explicit pool subtree (deduplicated by course).
        Set<Long> poolCourseIds = new HashSet<>();
        for (var descendant : subtree(node)) {
            for (var p : descendant.pool) poolCourseIds.add(p.courseId());
        }
        node.studyingCourseIds = new HashSet<>(poolCourseIds);
        BigDecimal studyingCredits = ZERO;
        for (var studying : studyingByCourse.values()) {
            if (poolCourseIds.contains(studying.courseId())) {
                studyingCredits = studyingCredits.add(studying.credits());
                node.studyingCount++;
            }
        }
        node.studyingCredits = studyingCredits;
        node.selfSatisfied =
                node.earnedCredits.compareTo(node.category.minCredits()) >= 0
                        && node.passedCount >= node.category.minCourses()
                        && node.missingRequired.isEmpty();

        var graduationChildren =
                node.children.stream()
                        .filter(c -> c.category.requirementLevel() == RequirementLevel.GRADUATION)
                        .toList();
        if (node.category.choiceMode() == ChoiceMode.CHOOSE_K) {
            int satisfied =
                    (int) graduationChildren.stream().filter(c -> c.rawSatisfied).count();
            node.rawSatisfied = node.selfSatisfied && satisfied >= node.category.minSubgroups();
            if (!node.rawSatisfied) {
                int shortage = Math.max(node.category.minSubgroups() - satisfied, 0);
                var nearest =
                        graduationChildren.stream()
                                .filter(c -> !c.rawSatisfied)
                                .sorted(
                                        Comparator.comparing((Node c) -> c.remainingCredits)
                                                .thenComparingInt(c -> c.remainingCourses)
                                                .thenComparingLong(c -> c.category.id()))
                                .limit(shortage)
                                .toList();
                node.remainingCredits =
                        nearest.stream().map(c -> c.remainingCredits).reduce(ZERO, BigDecimal::add);
                node.remainingCourses = nearest.stream().mapToInt(c -> c.remainingCourses).sum();
            }
        } else {
            node.rawSatisfied =
                    node.selfSatisfied
                            && graduationChildren.stream().allMatch(c -> c.rawSatisfied);
            if (!node.rawSatisfied) {
                node.remainingCredits =
                        node.category.minCredits().subtract(node.earnedCredits).max(ZERO);
                int childCourses =
                        graduationChildren.stream().mapToInt(c -> c.remainingCourses).sum();
                node.remainingCourses =
                        Math.max(
                                node.missingRequired.size() + childCourses,
                                Math.max(node.category.minCourses() - node.passedCount, 0));
            }
        }
    }

    private void markAlternatives(Node node) {
        if (node.alternative) {
            for (var child : node.children) {
                child.alternative = true;
                child.satisfiedBy = node.satisfiedBy;
                child.remainingCredits = ZERO;
                child.remainingCourses = 0;
                markAlternatives(child);
            }
            return;
        }
        if (node.category.choiceMode() == ChoiceMode.CHOOSE_K && node.rawSatisfied) {
            var satisfied =
                    node.children.stream()
                            .filter(
                                    c ->
                                            c.category.requirementLevel() == RequirementLevel.GRADUATION
                                                    && c.rawSatisfied)
                            .toList();
            String by = satisfied.stream().map(c -> c.category.name()).collect(Collectors.joining("、"));
            for (var child : node.children) {
                if (child.category.requirementLevel() == RequirementLevel.GRADUATION && !child.rawSatisfied) {
                    child.alternative = true;
                    child.satisfiedBy = by;
                    child.remainingCredits = ZERO;
                    child.remainingCourses = 0;
                    markAlternatives(child);
                }
            }
        }
        for (var child : node.children) {
            if (!child.alternative) markAlternatives(child);
        }
    }

    private List<CourseLine> courseLines(
            Node node,
            Map<Long, List<Hit>> hitsByCategory,
            Set<Long> passedCourseIds,
            Map<Long, Studying> studyingByCourse,
            Map<Long, CourseOffering> offerings,
            Map<Long, ProgressMapper.CourseInfo> allCourses) {
        List<CourseLine> lines = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        var hits = hitsByCategory.getOrDefault(node.category.id(), List.of());
        for (var p : node.pool) {
            seen.add(p.courseId());
            String status = "NOT_TAKEN";
            boolean passed = passedCourseIds.contains(p.courseId())
                    || studyingByCourse.containsKey(p.courseId());
            if (passedCourseIds.contains(p.courseId())) {
                var valid = hits.stream().filter(h -> h.courseId == p.courseId() && !h.capped).findFirst();
                var capped = hits.stream().filter(h -> h.courseId == p.courseId() && h.capped).findFirst();
                status = valid.isPresent() ? "PASSED" : capped.isPresent() ? "CAP_REACHED" : "PASSED";
            } else if (studyingByCourse.containsKey(p.courseId())) {
                status = "STUDYING";
            }
            var study = studyingByCourse.get(p.courseId());
            var offer = offerings.getOrDefault(p.courseId(), CourseOffering.none());
            lines.add(
                    new CourseLine(
                            p.courseId(), p.code(), p.name(), p.required(), p.catalogCredits(),
                            p.recognizedCredits(), status, p.ruleNote(), offer.status, offer.termName,
                            offer.currentSections, study == null ? null : study.sectionId(),
                            study == null ? null : study.classCode(), study == null ? null : study.source()));
        }
        for (var hit : hits) {
            if (!seen.add(hit.courseId)) continue;
            var offer = offerings.getOrDefault(hit.courseId, CourseOffering.none());
            var course = allCourses.get(hit.courseId);
            lines.add(
                    new CourseLine(
                            hit.courseId, course == null ? "" : course.code(),
                            course == null ? "" : course.name(), hit.required, hit.catalogCredits,
                            hit.recognizedCredits, hit.capped ? "CAP_REACHED" : "PASSED", hit.ruleNote,
                            offer.status, offer.termName, offer.currentSections, null, null, null));
        }
        return lines;
    }

    private static <T> List<Node> subtree(Node root) {
        List<Node> out = new ArrayList<>();
        collectSubtree(root, out);
        return out;
    }

    private static void collectSubtree(Node node, List<Node> out) {
        out.add(node);
        for (var child : node.children) collectSubtree(child, out);
    }

    private static Map<Long, CourseOffering> offeringInfo(
            List<ProgressMapper.OfferingTermRow> rows,
            long term,
            LocalDate termStart,
            Map<Long, ProgressMapper.CourseInfo> courses) {
        class Raw {
            int currentCount = 0;
            String currentTermName = null;
            String latestHistorical = null;
            LocalDate latestHistoricalStart = null;
        }
        Map<Long, Raw> map = new HashMap<>();
        for (var row : rows) {
            var raw = map.computeIfAbsent(row.courseId(), ignored -> new Raw());
            if (row.termId() == term) {
                raw.currentCount += row.sections();
                raw.currentTermName = row.termName();
            }
            else if (row.startsOn().isBefore(termStart)
                    && (raw.latestHistoricalStart == null || row.startsOn().isAfter(raw.latestHistoricalStart))) {
                raw.latestHistoricalStart = row.startsOn();
                raw.latestHistorical = row.termName();
            }
        }
        Map<Long, CourseOffering> out = new HashMap<>();
        for (var entry : map.entrySet()) {
            var raw = entry.getValue();
            if (raw.currentCount > 0) {
                out.put(entry.getKey(), new CourseOffering(OfferingStatus.OFFERED_CURRENT_TERM, raw.currentTermName, raw.currentCount));
            } else if (raw.latestHistorical != null) {
                out.put(entry.getKey(), new CourseOffering(OfferingStatus.OFFERED_HISTORICALLY, raw.latestHistorical, 0));
            }
        }
        return out;
    }

    private static List<Hit> structuralHits(
            PlanIndex index,
            long courseId,
            BigDecimal catalogCredits,
            String department,
            String courseCategory,
            Long manualCategoryId,
            BigDecimal manualCredits,
            String manualRuleNote,
            long resultId) {
        List<Hit> hits = new ArrayList<>();
        BigDecimal fallbackCatalog = catalogCredits == null ? ZERO : catalogCredits;
        for (var category : index.categories()) {
            Hit hit = null;
            if (manualCategoryId != null && manualCategoryId == category.id()) {
                hit =
                        new Hit(
                                category, "MANUAL",
                                manualCredits == null ? fallbackCatalog : manualCredits,
                                true, clean(manualRuleNote), false, null, fallbackCatalog, courseId, resultId);
            } else {
                var pool = index.poolByCategory().getOrDefault(category.id(), Map.of()).get(courseId);
                if (pool != null) {
                    hit =
                            new Hit(
                                    category, "POOL",
                                    pool.creditOverride() == null ? fallbackCatalog : pool.creditOverride(),
                                    pool.countsTowardTotal(), pool.ruleNote(), pool.required(), null,
                                    fallbackCatalog, courseId, resultId);
                } else {
                    for (var rule : index.rulesByCategory().getOrDefault(category.id(), List.of())) {
                        if (ruleMatches(index, rule, courseId, department, courseCategory)) {
                            hit =
                                    new Hit(
                                            category, "RULE",
                                            rule.creditOverride() == null ? fallbackCatalog : rule.creditOverride(),
                                            rule.countsTowardTotal(), rule.ruleNote(), false, rule.id(),
                                            fallbackCatalog, courseId, resultId);
                            break;
                        }
                    }
                }
            }
            if (hit != null) hits.add(hit);
        }
        return hits;
    }

    private static boolean ruleMatches(PlanIndex index, MatchRule rule, ProgressMapper.CourseInfo course) {
        return ruleMatches(index, rule, course.id(), course.department(), course.category());
    }

    private static boolean ruleMatches(PlanIndex index, MatchRule rule, long courseId, String department, String category) {
        if (rule.courseGroupId() != null
                && !index.groupMembers().getOrDefault(rule.courseGroupId(), Set.of()).contains(courseId)) return false;
        if (rule.department() != null && !rule.department().equals(department)) return false;
        if (rule.courseCategory() != null && !rule.courseCategory().equals(category)) return false;
        if (rule.excludeDepartment() == null) return true;
        if (department == null || department.isBlank() || "未标注".equals(department)) return false;
        return !rule.excludeDepartment().equals(department);
    }

    private static boolean isRepeatableHit(Hit hit, PlanIndex index) {
        if (index == null || hit.ruleId == null) return false;
        MatchRule rule = index.ruleById().get(hit.ruleId);
        return rule != null && "体育部".equals(rule.department());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? "" : value.strip();
    }

    private record RecordWork(ProgressMapper.ConfirmedRow row, int passNo, List<Hit> hits) {}

    private static final class Hit {
        final long resultId;
        final long categoryId;
        final String categoryPath;
        final RequirementLevel requirementLevel;
        final String source;
        final BigDecimal recognizedCredits;
        final boolean countsTowardTotal;
        final String ruleNote;
        final boolean required;
        final Long ruleId;
        final BigDecimal catalogCredits;
        final long courseId;
        boolean capped;

        Hit(
                Category category,
                String source,
                BigDecimal recognizedCredits,
                boolean countsTowardTotal,
                String ruleNote,
                boolean required,
                Long ruleId,
                BigDecimal catalogCredits,
                long courseId,
                long resultId) {
            this.categoryId = category.id();
            this.categoryPath = category.path();
            this.requirementLevel = category.requirementLevel();
            this.source = source;
            this.recognizedCredits = recognizedCredits == null ? ZERO : recognizedCredits;
            this.countsTowardTotal = countsTowardTotal;
            this.ruleNote = ruleNote == null ? "" : ruleNote;
            this.required = required;
            this.ruleId = ruleId;
            this.catalogCredits = catalogCredits;
            this.courseId = courseId;
            this.resultId = resultId;
        }
    }

    private static final class Node {
        final Category category;
        Node parent;
        final List<Node> children = new ArrayList<>();
        List<PoolCourse> pool = List.of();
        List<MatchRule> rules = List.of();
        LinkedHashMap<Long, BigDecimal> scopeValues = new LinkedHashMap<>();
        BigDecimal earnedCredits = ZERO;
        int passedCount = 0;
        BigDecimal studyingCredits = ZERO;
        int studyingCount = 0;
        Set<Long> studyingCourseIds = new HashSet<>();
        List<PoolCourse> missingRequired = new ArrayList<>();
        boolean selfSatisfied;
        boolean rawSatisfied;
        boolean alternative;
        String satisfiedBy;
        NodeStatus status = NodeStatus.IN_PROGRESS;
        BigDecimal remainingCredits = ZERO;
        int remainingCourses = 0;

        Node(Category category) {
            this.category = category;
        }
    }

    private static final class PlanIndex {
        final Plan plan;
        final Map<Long, List<MatchRule>> rulesByCategory;
        final Map<Long, MatchRule> ruleById;
        final Map<Long, Set<Long>> groupMembers;
        final Map<Long, Map<Long, PoolCourse>> poolByCategory;
        final List<Category> categories;

        PlanIndex(Plan plan, Map<Long, ProgressMapper.CourseInfo> courses) {
            this.plan = plan;
            this.categories = plan.categories();
            this.rulesByCategory =
                    plan.rules().stream().collect(Collectors.groupingBy(MatchRule::categoryId, LinkedHashMap::new, Collectors.toList()));
            this.ruleById =
                    plan.rules().stream().collect(Collectors.toMap(MatchRule::id, Function.identity()));
            this.groupMembers =
                    plan.groups().stream()
                            .collect(
                                    Collectors.toMap(
                                            CourseGroup::id,
                                            g -> g.members().stream().map(GroupCourse::courseId).collect(Collectors.toSet())));
            Map<Long, Map<Long, PoolCourse>> pool = new HashMap<>();
            for (var p : plan.pool()) {
                pool.computeIfAbsent(p.categoryId(), ignored -> new HashMap<>()).put(p.courseId(), p);
            }
            this.poolByCategory = pool;
        }

        List<Category> categories() {
            return categories;
        }

        Map<Long, List<MatchRule>> rulesByCategory() {
            return rulesByCategory;
        }

        Map<Long, MatchRule> ruleById() {
            return ruleById;
        }

        Map<Long, Set<Long>> groupMembers() {
            return groupMembers;
        }

        Map<Long, Map<Long, PoolCourse>> poolByCategory() {
            return poolByCategory;
        }
    }

    private record CourseOffering(OfferingStatus status, String termName, int currentSections) {
        static CourseOffering none() {
            return new CourseOffering(OfferingStatus.NO_OFFERING_DATA, null, 0);
        }
    }

    private record Evaluation(
            Plan plan,
            PlanIndex index,
            Counts counts,
            List<CategoryProgress> categories,
            List<Confirmed> confirmed,
            List<Studying> studying,
            int pendingRecognition,
            int pendingConfirmation,
            Set<Long> passedCourseIds,
            Set<Long> studyingCourseIds,
            Map<Long, ProgressMapper.CourseInfo> allCourses) {
        Overview overview() {
            return new Overview(
                    plan == null ? null : plan.version(),
                    counts,
                    categories,
                    confirmed,
                    studying,
                    pendingRecognition,
                    pendingConfirmation);
        }
    }
}
