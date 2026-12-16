package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.academic.TimeKind;
import edu.course.program.ProgramModels.Attribution;
import edu.course.progress.ProgressModels;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic constraint-driven section ranker (zero external/subjective signals).
 *
 * <p>Three layers for {@link SortMode#RECOMMENDED}:
 * <ol>
 *   <li>Hard Constraint Tier (0..3 ascending): directly enrollable &lt; conflict/full &lt;
 *       enrolled/same-course &lt; prior-passed/ineligible.</li>
 *   <li>Curriculum Value Score: graduation required missing (+1000), graduation open gap (+600),
 *       CHOOSE_K active-branch continuation (+150), multi-node synergy (+80*(k-1) up to +160),
 *       effective credit &amp; urgency bonus, advisory gap (+200).</li>
 *   <li>Feasibility Tie-breaker (capped at 150): campus transfer / main campus, major/year
 *       targeting, FIXED time kind, remaining seats health, assessment completeness.</li>
 * </ol>
 * Multi-section folding applies a slight penalty (-40 * min(m - 1, 3)) to the 2nd+ sections of the
 * same course within the same tier so page 1 surfaces more distinct courses.
 */
final class SectionRanker {
    private static final int SCORE_REQUIRED_MISSING = 1000;
    private static final int SCORE_GRADUATION_OPEN = 600;
    private static final int SCORE_CHOOSE_K_CONTINUATION = 150;
    private static final int SCORE_SYNERGY_PER_EXTRA = 80;
    private static final int SCORE_SYNERGY_CAP = 160;
    private static final int SCORE_EFFECTIVE_CREDIT_PER = 20;
    private static final int SCORE_EFFECTIVE_CREDIT_CAP = 100;
    private static final int SCORE_CONDITION_ONLY = 45;
    private static final int SCORE_URGENCY_PER_CREDIT = 4;
    private static final int SCORE_URGENCY_CAP = 60;
    private static final int SCORE_ADVISORY_OPEN = 200;

    private static final int FEAS_NO_CAMPUS_TRANSFER = 40;
    private static final int FEAS_MAIN_CAMPUS = 25;
    private static final int FEAS_TARGET_MAJOR = 20;
    private static final int FEAS_TARGET_YEAR = 15;
    private static final int FEAS_TIME_FIXED = 15;
    private static final int FEAS_TIME_FLEXIBLE = 5;
    private static final int FEAS_SEATS_CAP = 25;
    private static final int FEAS_ASSESSMENT = 10;
    private static final int FEAS_TOTAL_CAP = 150;

    private static final int MULTI_SECTION_PENALTY_STEP = 40;
    private static final int MULTI_SECTION_PENALTY_MAX_STEPS = 3;

    private SectionRanker() {}

    record Candidate(
            Section section,
            Check check,
            List<PriorStudy> priorStudies,
            List<Attribution> attributions) {}

    record Context(
            Student profile,
            String mainCampus,
            Set<Long> requiredMissingCourseIds,
            Map<Long, ProgressModels.CategoryProgress> openGradById,
            Map<Long, ProgressModels.CategoryProgress> openAdvisoryById,
            Set<Long> activeChooseKBranchIds) {

        static Context build(
                Student profile,
                List<Section> officialSections,
                ProgressModels.Overview overview) {
            String mainCampus = computeMainCampus(officialSections);
            Set<Long> requiredMissing = new HashSet<>();
            Map<Long, ProgressModels.CategoryProgress> openGrad = new LinkedHashMap<>();
            Map<Long, ProgressModels.CategoryProgress> openAdvisory = new LinkedHashMap<>();
            Set<Long> activeChooseKBranches = new HashSet<>();

            if (overview != null && overview.categories() != null) {
                Map<Long, ProgressModels.CategoryProgress> byId = new HashMap<>();
                Map<Long, List<ProgressModels.CategoryProgress>> childrenByParent = new HashMap<>();
                for (var cat : overview.categories()) {
                    byId.put(cat.id(), cat);
                    if (cat.parentId() != null) {
                        childrenByParent
                                .computeIfAbsent(cat.parentId(), ignored -> new ArrayList<>())
                                .add(cat);
                    }
                    boolean open =
                            cat.status() == ProgressModels.NodeStatus.IN_PROGRESS
                                    && (cat.counts().remainingCredits().signum() > 0
                                            || cat.counts().remainingCourses() > 0
                                            || !cat.actionableMissing().isEmpty());
                    if (!open) continue;
                    boolean advisory = "ADVISORY".equalsIgnoreCase(cat.requirementLevel());
                    if (advisory) {
                        openAdvisory.put(cat.id(), cat);
                    } else {
                        openGrad.put(cat.id(), cat);
                        for (var line : cat.actionableMissing()) {
                            requiredMissing.add(line.courseId());
                        }
                    }
                }
                for (var cat : overview.categories()) {
                    if (!"CHOOSE_K".equalsIgnoreCase(cat.choiceMode())) continue;
                    if (cat.status() != ProgressModels.NodeStatus.IN_PROGRESS) continue;
                    for (var child : childrenByParent.getOrDefault(cat.id(), List.of())) {
                        if (child.status() != ProgressModels.NodeStatus.IN_PROGRESS) continue;
                        if ("ADVISORY".equalsIgnoreCase(child.requirementLevel())) continue;
                        boolean invested =
                                child.counts().completedCredits().signum() > 0
                                        || child.counts().completedCourses() > 0
                                        || child.counts().studyingCredits().signum() > 0
                                        || child.counts().studyingCourses() > 0;
                        if (invested) {
                            collectSubtreeIds(child.id(), childrenByParent, activeChooseKBranches);
                        }
                    }
                }
            }
            return new Context(
                    profile,
                    mainCampus,
                    requiredMissing,
                    openGrad,
                    openAdvisory,
                    activeChooseKBranches);
        }

        private static void collectSubtreeIds(
                long id,
                Map<Long, List<ProgressModels.CategoryProgress>> childrenByParent,
                Set<Long> out) {
            if (!out.add(id)) return;
            for (var child : childrenByParent.getOrDefault(id, List.of())) {
                collectSubtreeIds(child.id(), childrenByParent, out);
            }
        }

        private static String computeMainCampus(List<Section> officialSections) {
            if (officialSections == null || officialSections.isEmpty()) return null;
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (var s : officialSections) {
                if (s.campus() == null || s.campus().isBlank()) continue;
                counts.merge(s.campus().strip(), 1, Integer::sum);
            }
            return counts.entrySet().stream()
                    .max(
                            Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue)
                                    .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                    .map(Map.Entry::getKey)
                    .orElse(null);
        }
    }

    record ScoreBreakdown(int tier, int curriculumScore, int feasibilityScore, int adjustedScore) {}

    static List<Candidate> rank(List<Candidate> candidates, SortMode mode, Context ctx) {
        if (candidates.size() <= 1) return List.copyOf(candidates);
        return switch (mode) {
            case CODE -> sortBy(
                    candidates,
                    Comparator.comparing((Candidate c) -> safe(c.section().code()))
                            .thenComparing(c -> safe(c.section().classCode()))
                            .thenComparingLong(c -> c.section().id()));
            case SEATS -> sortBy(
                    candidates,
                    Comparator.comparingInt(
                                    (Candidate c) ->
                                            -Math.max(0, c.section().capacity() - c.section().occupied()))
                            .thenComparing(c -> safe(c.section().code()))
                            .thenComparing(c -> safe(c.section().classCode()))
                            .thenComparingLong(c -> c.section().id()));
            case CREDITS -> sortBy(
                    candidates,
                    Comparator.comparing(
                                    (Candidate c) ->
                                            c.section().credits() == null
                                                    ? BigDecimal.ZERO
                                                    : c.section().credits(),
                                    Comparator.reverseOrder())
                            .thenComparing(c -> safe(c.section().code()))
                            .thenComparing(c -> safe(c.section().classCode()))
                            .thenComparingLong(c -> c.section().id()));
            case RECOMMENDED -> rankRecommended(candidates, ctx);
        };
    }

    static ScoreBreakdown evaluate(Candidate candidate, Context ctx) {
        int tier = computeTier(candidate);
        int curriculum = computeCurriculumScore(candidate, ctx);
        int feasibility = computeFeasibilityScore(candidate, ctx);
        return new ScoreBreakdown(tier, curriculum, feasibility, curriculum + feasibility);
    }

    private static List<Candidate> rankRecommended(List<Candidate> candidates, Context ctx) {
        record Scored(Candidate candidate, int tier, int rawScore) {}

        List<Scored> scored = new ArrayList<>(candidates.size());
        for (var c : candidates) {
            var b = evaluate(c, ctx);
            scored.add(new Scored(c, b.tier(), b.curriculumScore() + b.feasibilityScore()));
        }

        // First sort by raw score so we know each section's rank m within its (tier, courseId) group.
        scored.sort(
                Comparator.comparingInt(Scored::tier)
                        .thenComparingInt(s -> -s.rawScore())
                        .thenComparing(s -> safe(s.candidate().section().code()))
                        .thenComparing(s -> safe(s.candidate().section().classCode()))
                        .thenComparingLong(s -> s.candidate().section().id()));

        record FinalScored(Candidate candidate, int tier, int adjustedScore) {}
        Map<String, Integer> seenPerTierCourse = new HashMap<>();
        List<FinalScored> adjusted = new ArrayList<>(scored.size());
        for (var s : scored) {
            String key = s.tier() + ":" + s.candidate().section().courseId();
            int m = seenPerTierCourse.merge(key, 1, Integer::sum);
            int penalty =
                    m <= 1
                            ? 0
                            : MULTI_SECTION_PENALTY_STEP
                                    * Math.min(m - 1, MULTI_SECTION_PENALTY_MAX_STEPS);
            adjusted.add(new FinalScored(s.candidate(), s.tier(), s.rawScore() - penalty));
        }

        adjusted.sort(
                Comparator.comparingInt(FinalScored::tier)
                        .thenComparingInt(s -> -s.adjustedScore())
                        .thenComparing(s -> safe(s.candidate().section().code()))
                        .thenComparing(s -> safe(s.candidate().section().classCode()))
                        .thenComparingLong(s -> s.candidate().section().id()));

        return adjusted.stream().map(FinalScored::candidate).toList();
    }

    private static int computeTier(Candidate c) {
        Section s = c.section();
        if (s.source() != null) {
            return 2; // Already enrolled this term
        }
        boolean passedBefore =
                c.priorStudies() != null && c.priorStudies().stream().anyMatch(PriorStudy::passed);
        if (passedBefore) {
            return 3;
        }
        List<Reason> blocks = c.check() == null ? List.of() : c.check().addBlocks();
        boolean hardBlocked = false;
        boolean sameCourse = false;
        boolean conflictOrFull = false;
        for (var r : blocks) {
            switch (r.kind()) {
                case NOT_OPEN,
                        WINDOW_NOT_STARTED,
                        WINDOW_ENDED,
                        ADD_DEADLINE,
                        MAJOR,
                        ENTRY_YEAR -> hardBlocked = true;
                case SAME_COURSE -> sameCourse = true;
                case CONFLICT, FULL -> conflictOrFull = true;
                default -> {}
            }
        }
        if (hardBlocked) return 3;
        if (sameCourse) return 2;
        if (conflictOrFull) return 1;
        return 0;
    }

    private static int computeCurriculumScore(Candidate c, Context ctx) {
        if (ctx == null) return 0;
        long courseId = c.section().courseId();
        boolean isRequiredMissing = ctx.requiredMissingCourseIds().contains(courseId);
        List<Attribution> attrs = c.attributions() == null ? List.of() : c.attributions();

        Map<Long, ProgressModels.CategoryProgress> hitGrad = new LinkedHashMap<>();
        Map<Long, Attribution> hitGradAttr = new LinkedHashMap<>();
        boolean hitChooseKActive = false;
        boolean hitAdvisory = false;

        for (var attr : attrs) {
            var gradNode = ctx.openGradById().get(attr.categoryId());
            if (gradNode != null) {
                hitGrad.putIfAbsent(gradNode.id(), gradNode);
                hitGradAttr.putIfAbsent(gradNode.id(), attr);
                if (ctx.activeChooseKBranchIds().contains(gradNode.id())) {
                    hitChooseKActive = true;
                }
            } else if (ctx.openAdvisoryById().containsKey(attr.categoryId())) {
                hitAdvisory = true;
            }
        }

        if (!isRequiredMissing && hitGrad.isEmpty()) {
            return hitAdvisory ? SCORE_ADVISORY_OPEN : 0;
        }

        int score = isRequiredMissing ? SCORE_REQUIRED_MISSING : SCORE_GRADUATION_OPEN;
        if (hitChooseKActive) {
            score += SCORE_CHOOSE_K_CONTINUATION;
        }
        if (hitGrad.size() >= 2) {
            score += Math.min(SCORE_SYNERGY_CAP, SCORE_SYNERGY_PER_EXTRA * (hitGrad.size() - 1));
        }

        int bestCreditAndUrgency = 0;
        BigDecimal fallbackCredits =
                c.section().credits() == null ? BigDecimal.ZERO : c.section().credits();
        for (var entry : hitGrad.entrySet()) {
            var node = entry.getValue();
            var attr = hitGradAttr.get(entry.getKey());
            BigDecimal remaining = node.counts().remainingCredits();
            int creditPart;
            if (attr != null && !attr.countsTowardTotal()) {
                creditPart = SCORE_CONDITION_ONLY;
            } else {
                BigDecimal recognized =
                        attr != null && attr.recognizedCredits() != null
                                ? attr.recognizedCredits()
                                : fallbackCredits;
                BigDecimal eff =
                        remaining.signum() > 0 ? recognized.min(remaining) : BigDecimal.ZERO;
                creditPart =
                        Math.min(
                                SCORE_EFFECTIVE_CREDIT_CAP,
                                (int) Math.round(eff.doubleValue() * SCORE_EFFECTIVE_CREDIT_PER));
            }
            int urgencyPart =
                    Math.min(
                            SCORE_URGENCY_CAP,
                            (int) Math.round(Math.max(0.0, remaining.doubleValue()) * SCORE_URGENCY_PER_CREDIT));
            bestCreditAndUrgency = Math.max(bestCreditAndUrgency, creditPart + urgencyPart);
        }
        score += bestCreditAndUrgency;
        return score;
    }

    private static int computeFeasibilityScore(Candidate c, Context ctx) {
        Section s = c.section();
        int score = 0;

        boolean hasCampusTransfer =
                c.check() != null
                        && c.check().schedule().stream()
                                .anyMatch(a -> a.kind() == ScheduleKind.CAMPUS_TRANSFER);
        if (!hasCampusTransfer) {
            score += FEAS_NO_CAMPUS_TRANSFER;
        }
        if (ctx != null
                && ctx.mainCampus() != null
                && ctx.mainCampus().equals(safe(s.campus()))) {
            score += FEAS_MAIN_CAMPUS;
        }

        Student profile = ctx == null ? null : ctx.profile();
        if (profile != null) {
            if (s.requiredMajor() != null && s.requiredMajor().equals(profile.major())) {
                score += FEAS_TARGET_MAJOR;
            }
            if (s.requiredYear() != null && Objects.equals(s.requiredYear(), profile.entryYear())) {
                score += FEAS_TARGET_YEAR;
            }
        }

        if (s.timeKind() == TimeKind.FIXED) {
            score += FEAS_TIME_FIXED;
        } else if (s.timeKind() == TimeKind.FLEXIBLE) {
            score += FEAS_TIME_FLEXIBLE;
        }

        int remaining = Math.max(0, s.capacity() - s.occupied());
        if (remaining > 0) {
            int seatScore = (int) Math.floor(5.0 * Math.log(1.0 + remaining));
            score += Math.min(FEAS_SEATS_CAP, seatScore);
        }

        if (s.assessment() != null && !s.assessment().isBlank()) {
            score += FEAS_ASSESSMENT;
        }

        return Math.min(FEAS_TOTAL_CAP, score);
    }

    private static List<Candidate> sortBy(
            List<Candidate> candidates, Comparator<Candidate> comparator) {
        List<Candidate> copy = new ArrayList<>(candidates);
        copy.sort(comparator);
        return copy;
    }

    private static String safe(String s) {
        return s == null ? "" : s.strip();
    }
}
