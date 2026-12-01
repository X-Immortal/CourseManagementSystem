package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.shared.*;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

@Repository
public class ProgramRepository {
    private final ProgramVersionMapper versions;
    private final ProgramCategoryMapper categories;
    private final StudentProgramMapper studentPrograms;
    private final ProgramMapper mapper;

    ProgramRepository(
            ProgramVersionMapper versions,
            ProgramCategoryMapper categories,
            StudentProgramMapper studentPrograms,
            ProgramMapper mapper) {
        this.versions = versions;
        this.categories = categories;
        this.studentPrograms = studentPrograms;
        this.mapper = mapper;
    }

    public Options options() {
        return new Options(
                versions.listDesc().stream().map(ProgramRepository::toVersion).toList(),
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

    public Attribution attribution(long studentId, long courseId) {
        var result = mapper.attribution(studentId, courseId);
        return result != null ? result : new Attribution(null, null, null, null, null, null);
    }

    long insertVersion(NewVersion input) {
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

    long insertCategory(long version, Long parent, NewCategory c) {
        var entity = new ProgramCategoryEntity();
        entity.versionId = version;
        entity.parentId = parent;
        entity.name = c.name().strip();
        entity.minCredits = c.minCredits();
        entity.minCourses = c.minCourses();
        entity.notes = c.notes();
        categories.insert(entity);
        return entity.id;
    }

    void insertPoolCourse(long version, long category, NewPoolCourse item) {
        int rows = mapper.insertPoolCourse(version, category, item, item.ruleNote().strip());
        if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "课程池中的课程不存在");
    }

    void bind(long student, long version) {
        int rows = mapper.bind(student, version);
        if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "培养方案版本不存在");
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
