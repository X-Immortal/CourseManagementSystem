package edu.course.progress;

import static edu.course.progress.ProgramTreeSupport.buildCategoryPaths;
import static edu.course.progress.ProgramTreeSupport.collectSubtreeIds;
import static edu.course.progress.ProgramTreeSupport.groupChildren;
import static edu.course.progress.ProgramTreeSupport.scale2;
import static edu.course.progress.ProgramTreeSupport.trimOrEmpty;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import edu.course.progress.ProgressDtos.CategoryCourseItem;
import edu.course.progress.ProgressDtos.CategoryProgressNode;
import edu.course.progress.ProgressDtos.CorrectionLogItem;
import edu.course.progress.ProgressDtos.MissingRequiredCourse;
import edu.course.progress.ProgressDtos.ProgramOption;
import edu.course.progress.ProgressDtos.ProgressSummary;
import edu.course.progress.ProgressDtos.ResultTraceDetail;
import edu.course.progress.ProgressDtos.StudentInProgressItem;
import edu.course.progress.ProgressDtos.StudentInfo;
import edu.course.progress.ProgressDtos.StudentProgressOverview;
import edu.course.progress.ProgressDtos.StudentResultItem;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class StudentProgressService {
    private final ProgramMapper programMapper;
    private final ProgramCategoryMapper categoryMapper;
    private final ProgressReadMapper readMapper;

    StudentProgressService(
            ProgramMapper programMapper,
            ProgramCategoryMapper categoryMapper,
            ProgressReadMapper readMapper) {
        this.programMapper = programMapper;
        this.categoryMapper = categoryMapper;
        this.readMapper = readMapper;
    }

    StudentProgressOverview getOverview(long studentId, Long requestedProgramId) {
        var studentRow = readMapper.findStudent(studentId);
        if (studentRow == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到学生账号信息");
        }
        List<Program> programs = programMapper.selectList(
                new QueryWrapper<Program>().eq("is_active", true).orderByAsc("id"));
        if (programs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "尚未配置可用培养方案");
        }

        Program boundProgram = findBoundProgram(programs, studentRow);
        Program selectedProgram = selectProgram(programs, boundProgram, requestedProgramId);

        List<ProgramCategory> allCategories = categoryMapper.selectList(
                new QueryWrapper<ProgramCategory>().orderByAsc("sort_order", "id"));
        Map<Long, String> allCategoryPaths = buildCategoryPaths(allCategories);

        List<ProgramCategory> programCategories = allCategories.stream()
                .filter(c -> Objects.equals(c.programId, selectedProgram.id))
                .toList();
        Set<Long> programCategoryIds = new HashSet<>();
        for (ProgramCategory c : programCategories) {
            programCategoryIds.add(c.id);
        }

        List<ProgressReadMapper.CategoryCourseRow> mappings = readMapper.listProgramCategoryCourses(selectedProgram.id);
        Map<Long, List<ProgressReadMapper.CategoryCourseRow>> mappingsByCategory = new HashMap<>();
        Map<Long, List<Long>> categoriesByCourse = new HashMap<>();
        for (var m : mappings) {
            mappingsByCategory.computeIfAbsent(m.categoryId, ignored -> new ArrayList<>()).add(m);
            categoriesByCourse.computeIfAbsent(m.courseId, ignored -> new ArrayList<>()).add(m.categoryId);
        }

        List<ProgressReadMapper.ResultDetailRow> allResults = readMapper.listStudentResults(studentId);
        List<ProgressReadMapper.StudentEnrollmentRow> activeEnrollments = readMapper.listActiveStudentEnrollments(studentId);

        List<StudentResultItem> completedRecords = new ArrayList<>();
        List<StudentResultItem> failedRecords = new ArrayList<>();
        List<StudentResultItem> pendingRecognitionRecords = new ArrayList<>();
        Set<Long> countedCourseIds = new HashSet<>();
        Set<Long> failedCourseIds = new HashSet<>();
        Map<Long, String> completedStatusByCourse = new HashMap<>();

        for (var row : allResults) {
            if (!"CONFIRMED".equals(row.status)) {
                continue;
            }
            if (!Boolean.TRUE.equals(row.passed)) {
                failedCourseIds.add(row.courseId);
                failedRecords.add(toStudentResultItem(row, allCategoryPaths, ""));
                continue;
            }

            boolean isPendingFlag = "PENDING_RECOGNITION".equals(row.recognitionStatus);
            boolean hasCategoryInProgram = row.categoryId != null && programCategoryIds.contains(row.categoryId);
            boolean isCrossTermDuplicate = countedCourseIds.contains(row.courseId);

            if (isPendingFlag || !hasCategoryInProgram || isCrossTermDuplicate) {
                String reason = resolvePendingReason(row, hasCategoryInProgram, isCrossTermDuplicate);
                pendingRecognitionRecords.add(toStudentResultItem(row, allCategoryPaths, reason));
            } else {
                countedCourseIds.add(row.courseId);
                completedStatusByCourse.put(row.courseId, "COMPLETED");
                completedRecords.add(toStudentResultItem(row, allCategoryPaths, ""));
            }
        }

        List<StudentInProgressItem> inProgressRecords = new ArrayList<>();
        Set<Long> inProgressCourseIds = new HashSet<>();
        Set<Long> pendingConfirmationCourseIds = new HashSet<>();
        int pendingConfirmationCount = 0;

        for (var e : activeEnrollments) {
            if ("CONFIRMED".equals(e.resultStatus)) {
                continue;
            }
            String displayStatus = "SUBMITTED".equals(e.resultStatus) ? "PENDING_CONFIRMATION" : "IN_PROGRESS";
            if ("PENDING_CONFIRMATION".equals(displayStatus)) {
                pendingConfirmationCount++;
                pendingConfirmationCourseIds.add(e.courseId);
            }
            inProgressCourseIds.add(e.courseId);
            String catPath = resolveCoursePrimaryCategoryPath(e.courseId, categoriesByCourse, allCategoryPaths);
            inProgressRecords.add(new StudentInProgressItem(
                    e.enrollmentId,
                    e.sectionId,
                    e.termId,
                    e.termName,
                    e.courseId,
                    e.courseCode,
                    e.courseName,
                    scale2(e.catalogCredits),
                    e.classCode,
                    e.campus,
                    e.teacherName,
                    e.enrollmentSource,
                    displayStatus,
                    catPath));
        }

        Map<Long, List<ProgramCategory>> childrenMap = groupChildren(programCategories);
        List<CategoryProgressNode> tree = buildCategoryTree(
                null,
                childrenMap,
                allCategoryPaths,
                mappingsByCategory,
                completedRecords,
                inProgressRecords,
                categoriesByCourse,
                countedCourseIds,
                inProgressCourseIds,
                pendingConfirmationCourseIds,
                failedCourseIds);

        BigDecimal completedCredits = completedRecords.stream()
                .map(StudentResultItem::recognizedCredits)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal inProgressCredits = inProgressRecords.stream()
                .map(StudentInProgressItem::catalogCredits)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendingRecognitionCredits = pendingRecognitionRecords.stream()
                .map(StudentResultItem::recognizedCredits)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal requiredTotal = scale2(selectedProgram.totalCredits);
        BigDecimal remainingCredits = requiredTotal.subtract(completedCredits).max(BigDecimal.ZERO);

        var summary = new ProgressSummary(
                requiredTotal,
                scale2(completedCredits),
                completedRecords.size(),
                scale2(inProgressCredits),
                inProgressRecords.size(),
                scale2(remainingCredits),
                scale2(pendingRecognitionCredits),
                pendingRecognitionRecords.size(),
                failedRecords.size(),
                pendingConfirmationCount);

        List<ProgramOption> availablePrograms = programs.stream()
                .map(p -> toProgramOption(p, boundProgram != null && Objects.equals(p.id, boundProgram.id)))
                .toList();

        return new StudentProgressOverview(
                new StudentInfo(
                        studentRow.id,
                        studentRow.username,
                        studentRow.displayName,
                        studentRow.major,
                        studentRow.entryYear),
                toProgramOption(selectedProgram, boundProgram != null && Objects.equals(selectedProgram.id, boundProgram.id)),
                availablePrograms,
                summary,
                tree,
                completedRecords,
                inProgressRecords,
                failedRecords,
                pendingRecognitionRecords);
    }

    ResultTraceDetail getResultTrace(long studentId, long resultId) {
        var row = readMapper.findResultDetail(resultId);
        if (row == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到对应的修读记录");
        }
        if (!Objects.equals(row.studentId, studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无权查看其他学生的修读明细");
        }
        if (!"CONFIRMED".equals(row.status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该修读记录尚未确认生效，暂不提供认定追溯明细");
        }

        List<ProgramCategory> allCategories = categoryMapper.selectList(null);
        Map<Long, String> categoryPaths = buildCategoryPaths(allCategories);
        List<ProgressReadMapper.CorrectionLogRow> logRows = readMapper.listResultCorrections(resultId);

        List<CorrectionLogItem> corrections = logRows.stream()
                .map(log -> new CorrectionLogItem(
                        log.id,
                        log.resultId,
                        log.prevScore,
                        log.newScore,
                        log.prevPassed,
                        log.newPassed,
                        log.prevRecognizedCredits,
                        log.newRecognizedCredits,
                        log.prevCategoryId,
                        log.prevCategoryId == null ? "未归属" : categoryPaths.getOrDefault(log.prevCategoryId, "未归属"),
                        log.newCategoryId,
                        log.newCategoryId == null ? "未归属" : categoryPaths.getOrDefault(log.newCategoryId, "未归属"),
                        log.prevRecognitionStatus,
                        log.newRecognitionStatus,
                        trimOrEmpty(log.prevRecognitionRule),
                        trimOrEmpty(log.newRecognitionRule),
                        log.reason,
                        log.correctedBy,
                        log.correctedByName,
                        log.correctedAt))
                .toList();

        return new ResultTraceDetail(toStudentResultItem(row, categoryPaths, trimOrEmpty(row.pendingReason)), corrections);
    }

    private Program findBoundProgram(List<Program> programs, ProgressReadMapper.StudentRow student) {
        return programs.stream()
                .filter(p -> Objects.equals(p.major, student.major) && Objects.equals(p.entryYear, student.entryYear))
                .findFirst()
                .orElse(programs.get(0));
    }

    private Program selectProgram(List<Program> programs, Program boundProgram, Long requestedProgramId) {
        if (requestedProgramId == null) {
            return boundProgram;
        }
        return programs.stream()
                .filter(p -> Objects.equals(p.id, requestedProgramId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的培养方案版本"));
    }

    private ProgramOption toProgramOption(Program p, boolean isBound) {
        return new ProgramOption(
                p.id,
                p.code,
                p.name,
                p.major,
                p.entryYear,
                p.studyType,
                scale2(p.totalCredits),
                trimOrEmpty(p.description),
                isBound);
    }

    private StudentResultItem toStudentResultItem(
            ProgressReadMapper.ResultDetailRow row,
            Map<Long, String> categoryPaths,
            String overridePendingReason) {
        BigDecimal catalogCredits = scale2(row.catalogCredits);
        BigDecimal recognizedCredits = scale2(row.recognizedCredits);
        boolean creditDiff = Boolean.TRUE.equals(row.passed) && recognizedCredits.compareTo(catalogCredits) != 0;
        String categoryPath = row.categoryId == null
                ? "未归属"
                : categoryPaths.getOrDefault(row.categoryId, "未归属");
        String pendingReason = !trimOrEmpty(overridePendingReason).isEmpty()
                ? overridePendingReason.trim()
                : trimOrEmpty(row.pendingReason);
        String rule = trimOrEmpty(row.recognitionRule);
        if (rule.isEmpty() && Boolean.TRUE.equals(row.passed)) {
            rule = creditDiff ? "按管理员核定规则认定" : "按课程目录默认学分认定";
        }

        return new StudentResultItem(
                row.id,
                row.termId,
                row.termName,
                row.courseId,
                row.courseCode,
                row.courseName,
                row.sectionId,
                row.classCode,
                trimOrEmpty(row.teacherName),
                row.score,
                trimOrEmpty(row.gradeLabel),
                Boolean.TRUE.equals(row.passed),
                catalogCredits,
                recognizedCredits,
                creditDiff,
                row.categoryId,
                categoryPath,
                trimOrEmpty(row.recognitionStatus),
                rule,
                pendingReason,
                trimOrEmpty(row.confirmedByName),
                row.confirmedAt,
                row.correctionCount == null ? 0 : row.correctionCount);
    }

    private String resolvePendingReason(
            ProgressReadMapper.ResultDetailRow row,
            boolean hasCategoryInProgram,
            boolean isCrossTermDuplicate) {
        if (isCrossTermDuplicate) {
            return "跨学期重复修读同一课程号且已通过，按初版规则单列待认定，不重复计入已完成学分";
        }
        if (!trimOrEmpty(row.pendingReason).isEmpty()) {
            return row.pendingReason.trim();
        }
        if (row.categoryId == null) {
            return "尚未配置或指定培养方案归属类别，单列待认定";
        }
        if (!hasCategoryInProgram) {
            return "该课程归属类别不在当前查看的培养方案中，单列待认定";
        }
        return "待教务管理员核定归属规则";
    }

    private String resolveCoursePrimaryCategoryPath(
            long courseId,
            Map<Long, List<Long>> categoriesByCourse,
            Map<Long, String> categoryPaths) {
        List<Long> catIds = categoriesByCourse.get(courseId);
        if (catIds == null || catIds.isEmpty()) {
            return "未归属当前方案类别";
        }
        return categoryPaths.getOrDefault(catIds.get(0), "未归属当前方案类别");
    }

    private List<CategoryProgressNode> buildCategoryTree(
            Long parentId,
            Map<Long, List<ProgramCategory>> childrenMap,
            Map<Long, String> categoryPaths,
            Map<Long, List<ProgressReadMapper.CategoryCourseRow>> mappingsByCategory,
            List<StudentResultItem> completedRecords,
            List<StudentInProgressItem> inProgressRecords,
            Map<Long, List<Long>> categoriesByCourse,
            Set<Long> countedCourseIds,
            Set<Long> inProgressCourseIds,
            Set<Long> pendingConfirmationCourseIds,
            Set<Long> failedCourseIds) {

        List<ProgramCategory> nodes = childrenMap.getOrDefault(parentId, List.of());
        List<CategoryProgressNode> result = new ArrayList<>();

        for (ProgramCategory node : nodes) {
            Set<Long> subtreeIds = collectSubtreeIds(node.id, childrenMap);

            BigDecimal completedCredits = BigDecimal.ZERO;
            int completedCount = 0;
            for (StudentResultItem rec : completedRecords) {
                if (rec.categoryId() != null && subtreeIds.contains(rec.categoryId())) {
                    completedCredits = completedCredits.add(rec.recognizedCredits());
                    completedCount++;
                }
            }

            BigDecimal inProgressCredits = BigDecimal.ZERO;
            int inProgressCount = 0;
            Set<Long> seenInProgress = new HashSet<>();
            for (StudentInProgressItem ip : inProgressRecords) {
                List<Long> courseCats = categoriesByCourse.getOrDefault(ip.courseId(), List.of());
                boolean belongsToSubtree = courseCats.stream().anyMatch(subtreeIds::contains);
                if (belongsToSubtree && seenInProgress.add(ip.enrollmentId())) {
                    inProgressCredits = inProgressCredits.add(ip.catalogCredits());
                    inProgressCount++;
                }
            }

            Map<Long, ProgressReadMapper.CategoryCourseRow> uniquePoolCourses = new LinkedHashMap<>();
            for (Long cid : subtreeIds) {
                for (var mapping : mappingsByCategory.getOrDefault(cid, List.of())) {
                    uniquePoolCourses.putIfAbsent(mapping.courseId, mapping);
                }
            }
            BigDecimal poolCredits = uniquePoolCourses.values().stream()
                    .map(m -> scale2(m.catalogCredits))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            List<MissingRequiredCourse> missingRequired = uniquePoolCourses.values().stream()
                    .filter(m -> Boolean.TRUE.equals(m.isRequired))
                    .filter(m -> !countedCourseIds.contains(m.courseId) && !inProgressCourseIds.contains(m.courseId))
                    .map(m -> new MissingRequiredCourse(
                            m.courseId,
                            m.courseCode,
                            m.courseName,
                            scale2(m.catalogCredits)))
                    .toList();

            List<CategoryCourseItem> directCourses = mappingsByCategory.getOrDefault(node.id, List.of()).stream()
                    .map(m -> new CategoryCourseItem(
                            m.courseId,
                            m.courseCode,
                            m.courseName,
                            scale2(m.catalogCredits),
                            m.recognizedCredits == null ? scale2(m.catalogCredits) : scale2(m.recognizedCredits),
                            trimOrEmpty(m.recognitionRule),
                            Boolean.TRUE.equals(m.isRequired),
                            resolveCourseStatus(
                                    m.courseId,
                                    countedCourseIds,
                                    pendingConfirmationCourseIds,
                                    inProgressCourseIds,
                                    failedCourseIds)))
                    .toList();

            BigDecimal minCredits = scale2(node.minCredits);
            int minCourses = node.minCourses == null ? 0 : node.minCourses;
            BigDecimal remainingCredits = minCredits.subtract(completedCredits).max(BigDecimal.ZERO);
            int remainingCourses = Math.max(0, minCourses - completedCount);

            List<CategoryProgressNode> children = buildCategoryTree(
                    node.id,
                    childrenMap,
                    categoryPaths,
                    mappingsByCategory,
                    completedRecords,
                    inProgressRecords,
                    categoriesByCourse,
                    countedCourseIds,
                    inProgressCourseIds,
                    pendingConfirmationCourseIds,
                    failedCourseIds);

            result.add(new CategoryProgressNode(
                    node.id,
                    node.parentId,
                    node.name,
                    categoryPaths.getOrDefault(node.id, node.name),
                    minCredits,
                    minCourses,
                    trimOrEmpty(node.notes),
                    scale2(completedCredits),
                    completedCount,
                    scale2(inProgressCredits),
                    inProgressCount,
                    scale2(remainingCredits),
                    remainingCourses,
                    scale2(poolCredits),
                    uniquePoolCourses.size(),
                    missingRequired,
                    directCourses,
                    children));
        }
        return result;
    }

    private String resolveCourseStatus(
            long courseId,
            Set<Long> countedCourseIds,
            Set<Long> pendingConfirmationCourseIds,
            Set<Long> inProgressCourseIds,
            Set<Long> failedCourseIds) {
        if (countedCourseIds.contains(courseId)) {
            return "COMPLETED";
        }
        if (pendingConfirmationCourseIds.contains(courseId)) {
            return "PENDING_CONFIRMATION";
        }
        if (inProgressCourseIds.contains(courseId)) {
            return "IN_PROGRESS";
        }
        if (failedCourseIds.contains(courseId)) {
            return "FAILED";
        }
        return "NOT_TAKEN";
    }
}
