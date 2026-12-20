package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.academic.AcademicLocks;
import edu.course.shared.*;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Stream;

@Service
public class ProgramService {
    private final ProgramVersionMapper versions;
    private final ProgramCategoryMapper categories;
    private final StudentProgramMapper studentPrograms;
    private final ProgramMapper mapper;
    private final AcademicLocks locks;
    private final AuditTrail audit;

    public ProgramService(
            ProgramVersionMapper versions,
            ProgramCategoryMapper categories,
            StudentProgramMapper studentPrograms,
            ProgramMapper mapper,
            AcademicLocks locks,
            AuditTrail audit) {
        this.versions = versions;
        this.categories = categories;
        this.studentPrograms = studentPrograms;
        this.mapper = mapper;
        this.locks = locks;
        this.audit = audit;
    }

    public Options options() {
        return new Options(
                versions.listDesc().stream().map(ProgramService::toVersion).toList(),
                mapper.students(),
                mapper.courses(),
                mapper.categoryOptions());
    }

    public Plan studentPlan(long studentId) {
        Long versionId = studentPrograms.findVersionId(studentId);
        return versionId == null ? null : plan(versionId);
    }

    public Plan plan(long versionId) {
        var entity = versions.selectById(versionId);
        if (entity == null) {
            throw new DomainException(ErrorCode.NOT_FOUND, "培养方案版本不存在");
        }
        return new Plan(
                toVersion(entity), mapper.categories(versionId), mapper.pool(versionId),
                mapper.rules(versionId), groups());
    }

    public List<CourseGroup> groups() {
        var rows = mapper.groups();
        var members = mapper.groupMembers().stream()
                .collect(java.util.stream.Collectors.groupingBy(ProgramMapper.GroupMemberRow::groupId));
        return rows.stream()
                .map(
                        g ->
                                new CourseGroup(
                                        g.id(), g.code(), g.name(), g.description(),
                                        members.getOrDefault(g.id(), List.of()).stream()
                                                .map(m -> new GroupCourse(m.courseId(), m.code(), m.name(), m.credits()))
                                                .toList()))
                .toList();
    }

    @Transactional
    public List<CourseGroup> saveGroups(long actor, List<NewCourseGroup> input) {
        for (var group : input) {
            String code = group.code().strip();
            String name = group.name().strip();
            String description = group.description().strip();
            Long id = mapper.groupId(code);
            if (id == null) {
                id = mapper.insertGroup(code, name, description);
            } else {
                mapper.updateGroup(id, name, description);
                mapper.clearGroupMembers(id);
            }
            Set<Long> seen = new HashSet<>();
            for (Long courseId : group.courseIds()) {
                if (!seen.add(courseId)) {
                    throw new DomainException(ErrorCode.INVALID_INPUT, "课程包中课程不能重复");
                }
                if (mapper.insertGroupMember(id, courseId) == 0) {
                    throw new DomainException(ErrorCode.NOT_FOUND, "课程包中的课程不存在");
                }
            }
        }
        audit.record(actor, AuditAction.PUBLISH_PROGRAM, null, null, "更新共享课程包 " + input.size() + " 个");
        return groups();
    }

    @Transactional
    public long publish(long actor, NewVersion input) {
        long id = insertVersion(input);
        for (var category : input.categories()) insertCategory(id, null, category);
        audit.record(actor, AuditAction.PUBLISH_PROGRAM, null, null, "发布培养方案 " + input.code());
        return id;
    }

    private long insertVersion(NewVersion input) {
        var entity = new ProgramVersionEntity();
        entity.code = input.code().strip();
        entity.name = input.name().strip();
        entity.major = input.major().strip();
        entity.entryYear = input.entryYear();
        entity.studyType = input.studyType().strip();
        entity.minCredits = input.minCredits();
        entity.notes = input.notes();
        try {
            versions.insert(entity);
            return entity.id;
        } catch (DuplicateKeyException ex) {
            throw new DomainException(ErrorCode.CONFLICT, "版本编号已存在，请为新版本填写独立编号");
        }
    }

    private void insertCategory(long version, Long parent, NewCategory c) {
        ChoiceMode mode = c.choiceMode() == null ? ChoiceMode.ALL : c.choiceMode();
        int minSubgroups = mode == ChoiceMode.CHOOSE_K ? (c.minSubgroups() == null ? 0 : c.minSubgroups()) : 0;
        RequirementLevel level =
                c.requirementLevel() == null ? RequirementLevel.GRADUATION : c.requirementLevel();
        if (mode == ChoiceMode.CHOOSE_K && minSubgroups < 1) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "多选一子课组必须填写最少完成子路径数");
        }
        if (mode == ChoiceMode.CHOOSE_K && minSubgroups > c.children().size()) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "最少完成子路径数不能大于子节点数量");
        }
        var entity = new ProgramCategoryEntity();
        entity.versionId = version;
        entity.parentId = parent;
        entity.name = c.name().strip();
        entity.minCredits = c.minCredits();
        entity.minCourses = c.minCourses();
        entity.notes = c.notes();
        entity.choiceMode = mode.name();
        entity.minSubgroups = minSubgroups;
        entity.requirementLevel = level.name();
        categories.insert(entity);
        long category = entity.id;
        Set<Long> included = new HashSet<>();
        for (var item : c.courses()) {
            if (!included.add(item.courseId())) {
                throw new DomainException(ErrorCode.INVALID_INPUT, "同一要求节点中的课程不能重复");
            }
            boolean counts = item.countsTowardTotal() == null || item.countsTowardTotal();
            String note = item.ruleNote() == null ? "" : item.ruleNote().strip();
            int rows =
                    mapper.insertPoolCourse(version, category, item, counts, note);
            if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "课程池中的课程不存在");
        }
        for (var rule : c.rules()) {
            if (rule.courseGroupId() == null
                    && rule.department() == null
                    && rule.courseCategory() == null
                    && rule.excludeDepartment() == null) {
                throw new DomainException(ErrorCode.INVALID_INPUT, "匹配规则至少需要一个匹配条件");
            }
            boolean counts = rule.countsTowardTotal() == null || rule.countsTowardTotal();
            mapper.insertRule(
                    version,
                    category,
                    rule,
                    clean(rule.department()),
                    clean(rule.courseCategory()),
                    clean(rule.excludeDepartment()),
                    counts,
                    rule.ruleNote() == null ? "" : rule.ruleNote().strip());
        }
        for (var child : c.children()) insertCategory(version, category, child);
    }

    @Transactional
    public void bind(long actor, long student, long version) {
        locks.lockStudent(student);
        int rows = mapper.bind(student, version);
        if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "培养方案版本不存在");
        audit.record(actor, AuditAction.BIND_PROGRAM, null, student, "绑定培养方案版本 " + version);
    }

    private static final List<String> COMMON_MAJORS =
            List.of(
                    "软件工程",
                    "计算机科学与技术",
                    "人工智能",
                    "数据科学与大数据技术",
                    "智能科学与技术",
                    "集成电路设计与集成系统",
                    "电子信息科学与技术",
                    "通信工程",
                    "微电子科学与工程",
                    "光电信息科学与工程",
                    "自动化",
                    "信息管理与信息系统",
                    "数学与应用数学",
                    "信息与计算科学",
                    "统计学",
                    "物理学",
                    "应用物理学",
                    "天文学",
                    "化学",
                    "应用化学",
                    "生物科学",
                    "生物技术",
                    "生态学",
                    "大气科学",
                    "地理科学",
                    "地理信息科学",
                    "地质学",
                    "地球物理学",
                    "海洋科学",
                    "环境科学",
                    "环境工程",
                    "材料物理",
                    "材料化学",
                    "新能源科学与工程",
                    "生物医学工程",
                    "数字经济",
                    "经济学",
                    "金融学",
                    "金融工程",
                    "国际经济与贸易",
                    "工商管理",
                    "会计学",
                    "财务管理",
                    "市场营销",
                    "法学",
                    "汉语言文学",
                    "历史学",
                    "历史学（强基计划）",
                    "考古学",
                    "哲学",
                    "英语",
                    "日语",
                    "德语",
                    "法语",
                    "西班牙语",
                    "俄语",
                    "新闻学",
                    "广播电视学",
                    "广告学",
                    "社会学",
                    "心理学",
                    "行政管理",
                    "国际政治",
                    "临床医学",
                    "口腔医学",
                    "基础医学",
                    "建筑学",
                    "城乡规划",
                    "戏剧影视文学");

    private static final List<Integer> COMMON_ENTRY_YEARS = List.of(2026, 2025, 2024, 2023, 2022);

    public RegistrationProgramOptions registrationOptions() {
        var all = versions.listDesc();
        var majors =
                Stream.concat(
                                all.stream().map(v -> v.major).filter(m -> m != null && !m.isBlank()),
                                COMMON_MAJORS.stream())
                        .distinct()
                        .toList();
        var years =
                Stream.concat(
                                all.stream().map(v -> v.entryYear).filter(Objects::nonNull),
                                COMMON_ENTRY_YEARS.stream())
                        .distinct()
                        .sorted(Comparator.reverseOrder())
                        .toList();
        return new RegistrationProgramOptions(majors, years);
    }

    @Transactional
    public Version bindMatchingProgram(
            long actor, long student, String major, Integer entryYear) {
        if (major == null || major.isBlank() || entryYear == null) {
            return null;
        }
        String normalizedMajor = major.strip();
        var matched =
                versions.listDesc().stream()
                        .filter(
                                v ->
                                        normalizedMajor.equals(v.major)
                                                && Objects.equals(entryYear, v.entryYear))
                        .findFirst()
                        .orElse(null);
        if (matched == null) {
            return null;
        }
        bind(actor, student, matched.id);
        return toVersion(matched);
    }

    public record RegistrationProgramOptions(List<String> majors, List<Integer> entryYears) {}

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static Version toVersion(ProgramVersionEntity entity) {
        return new Version(
                entity.id,
                entity.code,
                entity.name,
                entity.major,
                entity.entryYear,
                entity.studyType,
                entity.minCredits,
                entity.notes);
    }
}
