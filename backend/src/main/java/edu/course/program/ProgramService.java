package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.academic.AcademicLocks;
import edu.course.shared.*;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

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
                mapper.courses());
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
        return new Plan(toVersion(entity), mapper.categories(versionId), mapper.pool(versionId));
    }

    public Attribution attribution(long studentId, long courseId, Long requestedCategory) {
        var result = mapper.attribution(studentId, courseId);
        var attribution =
                result != null ? result : new Attribution(null, null, null, null, null, null);
        if (requestedCategory != null && !requestedCategory.equals(attribution.categoryId())) {
            throw new DomainException(ErrorCode.INVALID_INPUT, "所选类别不属于该学生当前方案中的课程归属");
        }
        return attribution;
    }

    @Transactional
    public long publish(long actor, NewVersion input) {
        long id = insertVersion(input);
        Set<Long> included = new HashSet<>();
        for (var category : input.categories()) insertCategory(id, null, category, included);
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

    private void insertCategory(long version, Long parent, NewCategory c, Set<Long> included) {
        var entity = new ProgramCategoryEntity();
        entity.versionId = version;
        entity.parentId = parent;
        entity.name = c.name().strip();
        entity.minCredits = c.minCredits();
        entity.minCourses = c.minCourses();
        entity.notes = c.notes();
        categories.insert(entity);
        long category = entity.id;
        for (var item : c.courses()) {
            if (!included.add(item.courseId())) {
                throw new DomainException(ErrorCode.INVALID_INPUT, "同一课程在一个方案版本中只能归属一个类别");
            }
            int rows = mapper.insertPoolCourse(version, category, item, item.ruleNote().strip());
            if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "课程池中的课程不存在");
        }
        for (var child : c.children()) insertCategory(version, category, child, included);
    }

    @Transactional
    public void bind(long actor, long student, long version) {
        locks.lockStudent(student);
        int rows = mapper.bind(student, version);
        if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "培养方案版本不存在");
        audit.record(actor, AuditAction.BIND_PROGRAM, null, student, "绑定培养方案版本 " + version);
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
