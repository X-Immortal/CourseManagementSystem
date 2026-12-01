package edu.course.progress;

import static edu.course.progress.ProgressModels.*;

import edu.course.program.ProgramModels.*;
import edu.course.program.ProgramService;
import edu.course.results.ResultModels.Recognition;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProgressService {
    private final ProgressMapper mapper;
    private final ProgramService programs;

    public ProgressService(ProgressMapper mapper, ProgramService programs) {
        this.mapper = mapper;
        this.programs = programs;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Overview overview(long student, long term) {
        if (!mapper.termExists(term)) {
            throw new DomainException(ErrorCode.NOT_FOUND, "学期不存在");
        }
        var confirmed = mapper.confirmed(student, term);
        var studying = mapper.studying(student, term);
        Plan plan = programs.studentPlan(student);
        Map<Long, Confirmed> completed =
                confirmed.stream()
                        .filter(r -> r.recognition() == Recognition.COUNTED)
                        .collect(Collectors.toMap(Confirmed::courseId, Function.identity()));
        Set<Long> active = studying.stream().map(Studying::courseId).collect(Collectors.toSet());
        List<CategoryProgress> categories =
                plan == null ? List.of() : categories(plan, completed, active);
        BigDecimal earned =
                completed.values().stream()
                        .map(Confirmed::recognizedCredits)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal underway =
                studying.stream().map(Studying::credits).reduce(BigDecimal.ZERO, BigDecimal::add);
        int remaining =
                categories.stream()
                        .filter(c -> c.parentId() == null)
                        .mapToInt(c -> c.counts().remainingCourses())
                        .sum();
        BigDecimal required = plan == null ? BigDecimal.ZERO : plan.version().minCredits();
        int pending =
                (int)
                        confirmed.stream()
                                .filter(
                                        r ->
                                                r.recognition() != Recognition.COUNTED
                                                        && r.recognition() != Recognition.FAILED)
                                .count();
        return new Overview(
                plan == null ? null : plan.version(),
                new Counts(
                        earned,
                        completed.size(),
                        underway,
                        studying.size(),
                        required.subtract(earned).max(BigDecimal.ZERO),
                        remaining),
                categories,
                confirmed,
                studying,
                pending,
                (int) studying.stream().filter(Studying::pendingConfirmation).count());
    }

    private List<CategoryProgress> categories(
            Plan plan, Map<Long, Confirmed> completed, Set<Long> active) {
        var byParent =
                plan.categories().stream()
                        .filter(c -> c.parentId() != null)
                        .collect(Collectors.groupingBy(Category::parentId));
        var courses = plan.pool().stream().collect(Collectors.groupingBy(PoolCourse::categoryId));
        List<CategoryProgress> out = new ArrayList<>();
        for (var root : plan.categories()) {
            if (root.parentId() == null) summarize(root, byParent, courses, completed, active, out);
        }
        return out;
    }

    private CategoryProgress summarize(
            Category category,
            Map<Long, List<Category>> children,
            Map<Long, List<PoolCourse>> courses,
            Map<Long, Confirmed> completed,
            Set<Long> active,
            List<CategoryProgress> out) {
        var direct = courses.getOrDefault(category.id(), List.of());
        var missing = new ArrayList<PoolCourse>();
        int passed = 0, studying = 0, poolSize = direct.size();
        BigDecimal earned = BigDecimal.ZERO, underway = BigDecimal.ZERO, pool = BigDecimal.ZERO;
        for (var c : direct) {
            pool = pool.add(c.credits());
            var result = completed.get(c.courseId());
            if (result != null) {
                passed++;
                earned = earned.add(result.recognizedCredits());
            } else if (c.required()) missing.add(c);
            if (active.contains(c.courseId())) {
                studying++;
                underway = underway.add(c.credits());
            }
        }
        int childDeficit = missing.size();
        int position = out.size();
        for (var child : children.getOrDefault(category.id(), List.of())) {
            var sub = summarize(child, children, courses, completed, active, out);
            passed += sub.counts().completedCourses();
            earned = earned.add(sub.counts().completedCredits());
            studying += sub.counts().studyingCourses();
            underway = underway.add(sub.counts().studyingCredits());
            poolSize += sub.poolCourses();
            pool = pool.add(sub.poolCredits());
            childDeficit += sub.counts().remainingCourses();
            missing.addAll(sub.missingRequired());
        }
        var counts =
                new Counts(
                        earned,
                        passed,
                        underway,
                        studying,
                        category.minCredits().subtract(earned).max(BigDecimal.ZERO),
                        Math.max(childDeficit, category.minCourses() - passed));
        var summary =
                new CategoryProgress(
                        category.id(),
                        category.parentId(),
                        category.name(),
                        category.path(),
                        category.depth(),
                        category.minCredits(),
                        category.minCourses(),
                        category.notes(),
                        pool,
                        poolSize,
                        counts,
                        direct,
                        missing);
        out.add(position, summary);
        return summary;
    }
}
