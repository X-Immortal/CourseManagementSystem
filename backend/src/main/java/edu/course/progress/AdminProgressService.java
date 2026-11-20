package edu.course.progress;

import static edu.course.progress.ProgramTreeSupport.buildCategoryPaths;
import static edu.course.progress.ProgramTreeSupport.collectSubtreeIds;
import static edu.course.progress.ProgramTreeSupport.groupChildren;
import static edu.course.progress.ProgramTreeSupport.scale2;
import static edu.course.progress.ProgramTreeSupport.trimOrEmpty;

import edu.course.progress.ProgressDtos.ProgramInput;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import edu.course.progress.ProgressDtos.AdminCategoryCourseItem;
import edu.course.progress.ProgressDtos.AdminCategoryNode;
import edu.course.progress.ProgressDtos.AdminProgramWorkspace;
import edu.course.progress.ProgressDtos.AdminResultItem;
import edu.course.progress.ProgressDtos.AdminResultWorkspace;
import edu.course.progress.ProgressDtos.ConfirmResultRequest;
import edu.course.progress.ProgressDtos.CorrectResultRequest;
import edu.course.progress.ProgressDtos.CorrectionLogItem;
import edu.course.progress.ProgressDtos.CourseOption;
import edu.course.progress.ProgressDtos.CreateCategoryRequest;
import edu.course.progress.ProgressDtos.DirectResultRequest;
import edu.course.progress.ProgressDtos.FlatCategoryOption;
import edu.course.progress.ProgressDtos.ProgramOption;
import edu.course.progress.ProgressDtos.ReturnResultRequest;
import edu.course.progress.ProgressDtos.StudentOption;
import edu.course.progress.ProgressDtos.TermOption;
import edu.course.progress.ProgressDtos.UpdateCategoryRequest;
import edu.course.progress.ProgressDtos.UpsertCategoryCourseRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AdminProgressService {
    private final ProgramMapper programMapper;
    private final ProgramCategoryMapper categoryMapper;
    private final ProgramCategoryCourseMapper categoryCourseMapper;
    private final CourseResultMapper resultMapper;
    private final CourseResultCorrectionMapper correctionMapper;
    private final ProgressReadMapper readMapper;

    AdminProgressService(
            ProgramMapper programMapper,
            ProgramCategoryMapper categoryMapper,
            ProgramCategoryCourseMapper categoryCourseMapper,
            CourseResultMapper resultMapper,
            CourseResultCorrectionMapper correctionMapper,
            ProgressReadMapper readMapper) {
        this.programMapper = programMapper;
        this.categoryMapper = categoryMapper;
        this.categoryCourseMapper = categoryCourseMapper;
        this.resultMapper = resultMapper;
        this.correctionMapper = correctionMapper;
        this.readMapper = readMapper;
    }

    AdminResultWorkspace getResultWorkspace(String status, Long termId, Long studentId, String keyword) {
        String cleanStatus = trimOrEmpty(status).isEmpty() ? null : status.trim();
        String cleanKeyword = trimOrEmpty(keyword).isEmpty() ? null : keyword.trim();

        List<Program> programs = programMapper.selectList(new QueryWrapper<Program>().orderByAsc("id"));
        Map<Long, Program> programById = new HashMap<>();
        for (Program p : programs) {
            programById.put(p.id, p);
        }

        List<ProgramCategory> allCategories = categoryMapper.selectList(
                new QueryWrapper<ProgramCategory>().orderByAsc("program_id", "sort_order", "id"));
        Map<Long, String> categoryPaths = buildCategoryPaths(allCategories);
        List<ProgressReadMapper.CategoryCourseRow> allMappings = readMapper.listAllCategoryCourses();

        List<AdminResultItem> items = readMapper.listAdminResults(cleanStatus, termId, studentId, cleanKeyword).stream()
                .map(row -> toAdminResultItem(row, programs, programById, categoryPaths, allMappings))
                .toList();

        List<TermOption> terms = readMapper.listTerms().stream()
                .map(t -> new TermOption(t.id, t.name))
                .toList();
        List<StudentOption> students = readMapper.listStudents().stream()
                .map(s -> new StudentOption(s.id, s.username, s.displayName, s.major, s.entryYear))
                .toList();
        List<CourseOption> courses = readMapper.listCourses().stream()
                .map(c -> new CourseOption(c.id, c.code, c.name, scale2(c.credits), c.department, c.category))
                .toList();
        List<FlatCategoryOption> flatCategories = allCategories.stream()
                .map(c -> {
                    Program p = programById.get(c.programId);
                    return new FlatCategoryOption(
                            c.id,
                            c.programId,
                            p == null ? "" : p.name,
                            c.name,
                            categoryPaths.getOrDefault(c.id, c.name));
                })
                .toList();

        return new AdminResultWorkspace(terms, students, courses, flatCategories, items);
    }

    @Transactional
    AdminResultItem confirmResult(long adminId, long resultId, ConfirmResultRequest request) {
        CourseResult existing = lockForReview(resultId);
        if (existing.status != ResultStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "当前记录状态为 " + existing.status.name() + "，不可执行初次确认");
        }
        if (existing.passed == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "成绩尚未标明是否通过，无法确认");
        }

        applyRecognitionDecision(
                existing,
                Boolean.TRUE.equals(existing.passed),
                request.recognizedCredits(),
                request.categoryId(),
                request.recognitionStatus(),
                request.recognitionRule(),
                request.pendingReason());

        existing.status = ResultStatus.CONFIRMED;
        existing.reviewNote = trimOrEmpty(request.reviewNote());
        existing.confirmedBy = adminId;
        existing.confirmedAt = Instant.now();
        existing.updatedAt = existing.confirmedAt;
        resultMapper.updateById(existing);
        resultMapper.log(adminId,"CONFIRM_RESULT",existing.sectionId,existing.studentId,"确认修读结果 · "+existing.gradeLabel);

        return loadSingleAdminItem(resultId);
    }

    @Transactional
    AdminResultItem returnResult(long adminId, long resultId, ReturnResultRequest request) {
        CourseResult existing = lockForReview(resultId);
        if (existing.status != ResultStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "仅已提交待确认的记录可退回教师修改");
        }
        existing.status = ResultStatus.RETURNED;
        existing.reviewNote = request.reviewNote().trim();
        existing.updatedAt = Instant.now();
        resultMapper.updateById(existing);
        resultMapper.log(adminId,"RETURN_RESULT",existing.sectionId,existing.studentId,"退回修读结果 · "+existing.gradeLabel);
        return loadSingleAdminItem(resultId);
    }

    @Transactional
    AdminResultItem correctResult(long adminId, long resultId, CorrectResultRequest request) {
        CourseResult existing = lockForReview(resultId);
        if (existing.status != ResultStatus.CONFIRMED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "仅已确认生效的记录可执行更正留痕；待确认记录请直接审核或退回");
        }

        CourseResultCorrection log = new CourseResultCorrection();
        log.resultId = existing.id;
        log.prevScore = existing.score;
        log.prevPassed = existing.passed;
        log.prevRecognizedCredits = existing.recognizedCredits;
        log.prevCategoryId = existing.categoryId;
        log.prevRecognitionStatus = existing.recognitionStatus;
        log.prevRecognitionRule = trimOrEmpty(existing.recognitionRule);

        existing.score = request.score();
        existing.gradeLabel = request.gradeLabel().trim();
        existing.passed = request.passed();
        applyRecognitionDecision(
                existing,
                Boolean.TRUE.equals(request.passed()),
                request.recognizedCredits(),
                request.categoryId(),
                request.recognitionStatus(),
                request.recognitionRule(),
                request.pendingReason());

        Instant now = Instant.now();
        existing.confirmedBy = adminId;
        existing.confirmedAt = now;
        existing.updatedAt = now;
        resultMapper.updateById(existing);

        log.newScore = existing.score;
        log.newPassed = existing.passed;
        log.newRecognizedCredits = existing.recognizedCredits;
        log.newCategoryId = existing.categoryId;
        log.newRecognitionStatus = existing.recognitionStatus;
        log.newRecognitionRule = trimOrEmpty(existing.recognitionRule);
        log.reason = request.reason().trim();
        log.correctedBy = adminId;
        log.correctedAt = now;
        correctionMapper.insert(log);
        resultMapper.log(adminId,"CORRECT_RESULT",existing.sectionId,existing.studentId,"更正修读结果 · "+existing.gradeLabel);

        return loadSingleAdminItem(resultId);
    }

    @Transactional
    AdminResultItem createDirectResult(long adminId, DirectResultRequest request) {
        resultMapper.lockStudent(request.studentId());
        if (readMapper.findStudent(request.studentId()) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的学生账号");
        }
        var course = readMapper.findCourse(request.courseId());
        if (course == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的课程");
        }
        boolean termExists = readMapper.listTerms().stream().anyMatch(t -> Objects.equals(t.id, request.termId()));
        if (!termExists) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的学期");
        }

        if (resultMapper.exists(new QueryWrapper<CourseResult>().eq("student_id", request.studentId())
                .eq("term_id", request.termId()).eq("course_id", request.courseId()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该生本学期已有此课程的修读记录");
        }
        Instant now = Instant.now();
        CourseResult created = new CourseResult();
        created.studentId = request.studentId();
        created.termId = request.termId();
        created.courseId = request.courseId();
        created.sectionId = null;
        created.score = request.score();
        created.gradeLabel = request.gradeLabel().trim();
        created.passed = request.passed();
        created.status = ResultStatus.CONFIRMED;
        created.catalogCredits = scale2(course.credits);
        created.teacherNote = "教务管理员直接录入";
        created.reviewNote = trimOrEmpty(request.reviewNote());
        created.submittedBy = adminId;
        created.submittedAt = now;
        created.confirmedBy = adminId;
        created.confirmedAt = now;
        created.updatedAt = now;

        applyRecognitionDecision(
                created,
                Boolean.TRUE.equals(request.passed()),
                request.recognizedCredits(),
                request.categoryId(),
                request.recognitionStatus(),
                request.recognitionRule(),
                request.pendingReason());

        resultMapper.insert(created);
        resultMapper.log(adminId,"RECORD_RESULT",created.sectionId,created.studentId,"直接登记修读结果 · "+created.gradeLabel);
        return loadSingleAdminItem(created.id);
    }

    List<CorrectionLogItem> listCorrections(long resultId) {
        requireResult(resultId);
        List<ProgramCategory> allCategories = categoryMapper.selectList(null);
        Map<Long, String> categoryPaths = buildCategoryPaths(allCategories);
        return readMapper.listResultCorrections(resultId).stream()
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
    }

    @Transactional
    AdminProgramWorkspace saveProgram(Long id, ProgramInput input) {
        Program program = id == null ? new Program() : programMapper.selectById(id);
        if (program == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"培养方案不存在");
        if (id != null && (!program.major.equals(input.major().trim()) || !program.entryYear.equals(input.entryYear())
                || !program.studyType.equals(input.studyType().trim()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"适用年级、专业或修读类型改变时，请建立新的方案版本");
        }
        program.code=input.code().trim();
        program.name=input.name().trim();
        program.major=input.major().trim();
        program.entryYear=input.entryYear();
        program.studyType=input.studyType().trim();
        program.totalCredits=input.totalCredits();
        program.description=trimOrEmpty(input.description());
        program.isActive=true;
        try {
            if(id==null) programMapper.insert(program); else programMapper.updateById(program);
        } catch (org.springframework.dao.DuplicateKeyException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"方案编号或同专业、年级、修读类型的版本已经存在");
        }
        return getProgramWorkspace(program.id);
    }

    AdminProgramWorkspace getProgramWorkspace(Long requestedProgramId) {
        List<Program> programs = programMapper.selectList(new QueryWrapper<Program>().orderByAsc("id"));
        if (programs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "尚未配置培养方案");
        }
        Program selected = requestedProgramId == null
                ? programs.get(0)
                : programs.stream()
                        .filter(p -> Objects.equals(p.id, requestedProgramId))
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的培养方案"));

        List<ProgramCategory> categories = categoryMapper.selectList(
                new QueryWrapper<ProgramCategory>().eq("program_id", selected.id).orderByAsc("sort_order", "id"));
        Map<Long, String> paths = buildCategoryPaths(categories);
        Map<Long, List<ProgramCategory>> childrenMap = groupChildren(categories);

        List<ProgressReadMapper.CategoryCourseRow> mappings = readMapper.listProgramCategoryCourses(selected.id);
        Map<Long, List<ProgressReadMapper.CategoryCourseRow>> mappingsByCategory = new HashMap<>();
        for (var m : mappings) {
            mappingsByCategory.computeIfAbsent(m.categoryId, ignored -> new ArrayList<>()).add(m);
        }

        List<AdminCategoryNode> tree = buildAdminCategoryTree(null, childrenMap, paths, mappingsByCategory);
        List<ProgramOption> programOptions = programs.stream()
                .map(p -> new ProgramOption(
                        p.id,
                        p.code,
                        p.name,
                        p.major,
                        p.entryYear,
                        p.studyType,
                        scale2(p.totalCredits),
                        trimOrEmpty(p.description),
                        false))
                .toList();
        ProgramOption selectedOption = programOptions.stream()
                .filter(p -> p.id() == selected.id)
                .findFirst()
                .orElseThrow();
        List<CourseOption> allCourses = readMapper.listCourses().stream()
                .map(c -> new CourseOption(c.id, c.code, c.name, scale2(c.credits), c.department, c.category))
                .toList();

        return new AdminProgramWorkspace(programOptions, selectedOption, tree, allCourses);
    }

    @Transactional
    AdminProgramWorkspace updateCategory(long categoryId, UpdateCategoryRequest request) {
        ProgramCategory existing = categoryMapper.selectById(categoryId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的培养方案类别");
        }
        existing.name = request.name().trim();
        existing.minCredits = scale2(request.minCredits());
        existing.minCourses = request.minCourses();
        existing.notes = trimOrEmpty(request.notes());
        categoryMapper.updateById(existing);
        return getProgramWorkspace(existing.programId);
    }

    @Transactional
    AdminProgramWorkspace createCategory(long programId, CreateCategoryRequest request) {
        Program program = programMapper.selectById(programId);
        if (program == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的培养方案");
        }
        if (request.parentId() != null) {
            ProgramCategory parent = categoryMapper.selectById(request.parentId());
            if (parent == null || !Objects.equals(parent.programId, programId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "上级类别不属于当前培养方案");
            }
        }
        ProgramCategory created = new ProgramCategory();
        created.programId = programId;
        created.parentId = request.parentId();
        created.name = request.name().trim();
        created.minCredits = scale2(request.minCredits());
        created.minCourses = request.minCourses();
        created.sortOrder = request.sortOrder();
        created.notes = trimOrEmpty(request.notes());
        categoryMapper.insert(created);
        return getProgramWorkspace(programId);
    }

    @Transactional
    AdminProgramWorkspace upsertCategoryCourse(long categoryId, UpsertCategoryCourseRequest request) {
        ProgramCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的培养方案类别");
        }
        if (readMapper.findCourse(request.courseId()) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的课程");
        }
        ProgramCategoryCourse existing = categoryCourseMapper.selectOne(new QueryWrapper<ProgramCategoryCourse>()
                .eq("category_id", categoryId)
                .eq("course_id", request.courseId()));
        if (existing == null) {
            ProgramCategoryCourse created = new ProgramCategoryCourse();
            created.categoryId = categoryId;
            created.courseId = request.courseId();
            created.isRequired = request.isRequired();
            created.recognizedCredits = request.recognizedCredits() == null ? null : scale2(request.recognizedCredits());
            created.recognitionRule = trimOrEmpty(request.recognitionRule());
            categoryCourseMapper.insert(created);
        } else {
            existing.isRequired = request.isRequired();
            existing.recognizedCredits = request.recognizedCredits() == null ? null : scale2(request.recognizedCredits());
            existing.recognitionRule = trimOrEmpty(request.recognitionRule());
            categoryCourseMapper.updateById(existing);
        }
        return getProgramWorkspace(category.programId);
    }

    @Transactional
    AdminProgramWorkspace deleteCategoryCourse(long categoryId, long courseId) {
        ProgramCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的培养方案类别");
        }
        categoryCourseMapper.delete(new QueryWrapper<ProgramCategoryCourse>()
                .eq("category_id", categoryId)
                .eq("course_id", courseId));
        return getProgramWorkspace(category.programId);
    }

    private void applyRecognitionDecision(
            CourseResult target,
            boolean passed,
            BigDecimal recognizedCredits,
            Long categoryId,
            RecognitionStatus recognitionStatus,
            String recognitionRule,
            String pendingReason) {

        if (!passed) {
            target.recognizedCredits = BigDecimal.ZERO.setScale(2);
            target.categoryId = validateCategoryIfPresent(categoryId);
            target.recognitionStatus = RecognitionStatus.NORMAL;
            target.recognitionRule = trimOrEmpty(recognitionRule).isEmpty()
                    ? "考核未通过，不计入已获学分"
                    : recognitionRule.trim();
            target.pendingReason = "";
            return;
        }

        if (resultMapper.alreadyEarned(target.studentId, target.courseId, target.termId)) {
            recognitionStatus = RecognitionStatus.PENDING_RECOGNITION;
            pendingReason = "该课程已在先前学期通过并认定，本次修读单列待认定";
        }
        if (recognitionStatus == RecognitionStatus.PENDING_RECOGNITION || categoryId == null) {
            target.categoryId = validateCategoryIfPresent(categoryId);
            target.recognizedCredits = scale2(recognizedCredits);
            target.recognitionStatus = RecognitionStatus.PENDING_RECOGNITION;
            target.recognitionRule = trimOrEmpty(recognitionRule);
            target.pendingReason = trimOrEmpty(pendingReason).isEmpty()
                    ? "未指定唯一归属类别或待核定认定规则，单列待认定"
                    : pendingReason.trim();
            return;
        }

        target.categoryId = validateCategoryIfPresent(categoryId);
        target.recognizedCredits = scale2(recognizedCredits);
        target.recognitionStatus = RecognitionStatus.NORMAL;
        String cleanRule = trimOrEmpty(recognitionRule);
        if (cleanRule.isEmpty()) {
            cleanRule = target.recognizedCredits.compareTo(scale2(target.catalogCredits)) == 0
                    ? "按课程目录默认学分认定"
                    : "按教务管理员核定学分认定";
        }
        target.recognitionRule = cleanRule;
        target.pendingReason = "";
    }

    private Long validateCategoryIfPresent(Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        if (categoryMapper.selectById(categoryId) == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "指定的培养方案类别不存在");
        }
        return categoryId;
    }

    private CourseResult lockForReview(long resultId) {
        CourseResult result = requireResult(resultId);
        resultMapper.lockStudent(result.studentId);
        return resultMapper.lockResult(resultId);
    }

    private CourseResult requireResult(long resultId) {
        CourseResult existing = resultMapper.selectById(resultId);
        if (existing == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的修读记录");
        }
        return existing;
    }

    private AdminResultItem loadSingleAdminItem(long resultId) {
        var row = readMapper.findResultDetail(resultId);
        if (row == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "未找到指定的修读记录");
        }
        List<Program> programs = programMapper.selectList(new QueryWrapper<Program>().orderByAsc("id"));
        Map<Long, Program> programById = new HashMap<>();
        for (Program p : programs) {
            programById.put(p.id, p);
        }
        List<ProgramCategory> allCategories = categoryMapper.selectList(null);
        Map<Long, String> categoryPaths = buildCategoryPaths(allCategories);
        List<ProgressReadMapper.CategoryCourseRow> allMappings = readMapper.listAllCategoryCourses();
        return toAdminResultItem(row, programs, programById, categoryPaths, allMappings);
    }

    private AdminResultItem toAdminResultItem(
            ProgressReadMapper.ResultDetailRow row,
            List<Program> programs,
            Map<Long, Program> programById,
            Map<Long, String> categoryPaths,
            List<ProgressReadMapper.CategoryCourseRow> allMappings) {

        Program boundProgram = programs.stream()
                .filter(p -> Objects.equals(p.major, row.studentMajor)
                        && Objects.equals(p.entryYear, row.studentEntryYear))
                .findFirst()
                .orElse(null);

        Long suggestedCatId = row.categoryId;
        BigDecimal suggestedCredits = row.recognizedCredits != null
                ? scale2(row.recognizedCredits)
                : scale2(row.catalogCredits);
        String suggestedRule = trimOrEmpty(row.recognitionRule);

        if (Boolean.FALSE.equals(row.passed)) {
            suggestedCredits = BigDecimal.ZERO.setScale(2);
            if (suggestedRule.isEmpty()) {
                suggestedRule = "考核未通过，不计入已获学分";
            }
        } else if (suggestedCatId == null && boundProgram != null) {
            List<ProgressReadMapper.CategoryCourseRow> matches = allMappings.stream()
                    .filter(m -> Objects.equals(m.programId, boundProgram.id) && Objects.equals(m.courseId, row.courseId))
                    .toList();
            if (matches.size() == 1) {
                var m = matches.get(0);
                suggestedCatId = m.categoryId;
                suggestedCredits = m.recognizedCredits != null ? scale2(m.recognizedCredits) : scale2(row.catalogCredits);
                suggestedRule = !trimOrEmpty(m.recognitionRule).isEmpty()
                        ? m.recognitionRule.trim()
                        : "按培养方案类别映射默认学分认定";
            }
        }
        if (Boolean.TRUE.equals(row.passed) && suggestedRule.isEmpty()) {
            suggestedRule = "按课程目录默认学分认定";
        }

        String categoryPath = row.categoryId == null ? "未归属" : categoryPaths.getOrDefault(row.categoryId, "未归属");
        String suggestedPath = suggestedCatId == null ? "未归属（建议待认定或手动指定）" : categoryPaths.getOrDefault(suggestedCatId, "未归属");

        return new AdminResultItem(
                row.id,
                row.studentId,
                row.studentUsername,
                row.studentName,
                trimOrEmpty(row.studentMajor),
                row.studentEntryYear,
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
                row.passed,
                row.status,
                scale2(row.catalogCredits),
                row.recognizedCredits == null ? null : scale2(row.recognizedCredits),
                suggestedCredits,
                row.categoryId,
                categoryPath,
                suggestedCatId,
                suggestedPath,
                trimOrEmpty(row.recognitionStatus),
                trimOrEmpty(row.recognitionRule),
                suggestedRule,
                trimOrEmpty(row.pendingReason),
                trimOrEmpty(row.teacherNote),
                trimOrEmpty(row.reviewNote),
                row.submittedAt,
                trimOrEmpty(row.confirmedByName),
                row.confirmedAt,
                row.correctionCount == null ? 0 : row.correctionCount);
    }

    private List<AdminCategoryNode> buildAdminCategoryTree(
            Long parentId,
            Map<Long, List<ProgramCategory>> childrenMap,
            Map<Long, String> paths,
            Map<Long, List<ProgressReadMapper.CategoryCourseRow>> mappingsByCategory) {

        List<ProgramCategory> nodes = childrenMap.getOrDefault(parentId, List.of());
        List<AdminCategoryNode> result = new ArrayList<>();
        for (ProgramCategory node : nodes) {
            Set<Long> subtreeIds = collectSubtreeIds(node.id, childrenMap);
            Map<Long, ProgressReadMapper.CategoryCourseRow> uniquePool = new LinkedHashMap<>();
            for (Long cid : subtreeIds) {
                for (var m : mappingsByCategory.getOrDefault(cid, List.of())) {
                    uniquePool.putIfAbsent(m.courseId, m);
                }
            }
            BigDecimal poolCredits = uniquePool.values().stream()
                    .map(m -> scale2(m.catalogCredits))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            List<AdminCategoryCourseItem> directCourses = mappingsByCategory.getOrDefault(node.id, List.of()).stream()
                    .map(m -> new AdminCategoryCourseItem(
                            m.id,
                            m.categoryId,
                            m.courseId,
                            m.courseCode,
                            m.courseName,
                            scale2(m.catalogCredits),
                            m.department,
                            Boolean.TRUE.equals(m.isRequired),
                            m.recognizedCredits == null ? null : scale2(m.recognizedCredits),
                            trimOrEmpty(m.recognitionRule)))
                    .toList();

            result.add(new AdminCategoryNode(
                    node.id,
                    node.programId,
                    node.parentId,
                    node.name,
                    paths.getOrDefault(node.id, node.name),
                    scale2(node.minCredits),
                    node.minCourses == null ? 0 : node.minCourses,
                    node.sortOrder == null ? 0 : node.sortOrder,
                    trimOrEmpty(node.notes),
                    scale2(poolCredits),
                    uniquePool.size(),
                    directCourses,
                    buildAdminCategoryTree(node.id, childrenMap, paths, mappingsByCategory)));
        }
        return result;
    }
}
