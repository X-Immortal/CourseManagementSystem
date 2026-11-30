package edu.course.program;

import static edu.course.program.ProgramModels.*;

import edu.course.shared.*;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class ProgramRepository {
    private final JdbcClient db;

    public ProgramRepository(JdbcClient db) {
        this.db = db;
    }

    public Options options() {
        return new Options(
                db.sql("SELECT * FROM program_version ORDER BY id DESC")
                        .query(Version.class)
                        .list(),
                db.sql(
                                """
                                SELECT u.id,u.username,u.display_name,b.version_id FROM app_user u
                                LEFT JOIN student_program b ON b.student_id=u.id WHERE role='STUDENT' ORDER BY u.username
                                """)
                        .query(Student.class)
                        .list(),
                db.sql("SELECT id,code,name,credits FROM course ORDER BY code")
                        .query(Course.class)
                        .list());
    }

    public Plan studentPlan(long studentId) {
        return db.sql("SELECT version_id FROM student_program WHERE student_id=?")
                .param(studentId)
                .query(Long.class)
                .optional()
                .map(this::plan)
                .orElse(null);
    }

    public Plan plan(long versionId) {
        var version =
                db.sql("SELECT * FROM program_version WHERE id=?")
                        .param(versionId)
                        .query(Version.class)
                        .optional()
                        .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "培养方案版本不存在"));
        var categories =
                db.sql(
                                """
                                SELECT c.*,t.path,t.depth FROM program_category c JOIN program_category_tree t ON t.id=c.id
                                WHERE c.version_id=? ORDER BY c.id
                                """)
                        .param(versionId)
                        .query(Category.class)
                        .list();
        var pool =
                db.sql(
                                """
                                SELECT p.*,c.code,c.name,c.credits AS catalog_credits FROM program_pool p JOIN course c ON c.id=p.course_id
                                WHERE p.version_id=? ORDER BY p.category_id,c.code
                                """)
                        .param(versionId)
                        .query(PoolCourse.class)
                        .list();
        return new Plan(version, categories, pool);
    }

    public Attribution attribution(long studentId, long courseId) {
        return db.sql(
                        """
                        SELECT b.version_id,v.code AS version_code,p.category_id,t.path AS category_path,p.credits,p.rule_note
                        FROM student_program b JOIN program_version v ON v.id=b.version_id
                        LEFT JOIN program_pool p ON p.version_id=b.version_id AND p.course_id=?
                        LEFT JOIN program_category_tree t ON t.id=p.category_id WHERE b.student_id=?
                        """)
                .param(courseId)
                .param(studentId)
                .query(Attribution.class)
                .optional()
                .orElse(new Attribution(null, null, null, null, null, null));
    }

    long insertVersion(NewVersion input) {
        try {
            return db.sql(
                            """
                            INSERT INTO program_version(code,name,major,entry_year,study_type,min_credits,notes)
                            VALUES(?,?,?,?,?,?,?) RETURNING id
                            """)
                    .params(
                            input.code().strip(),
                            input.name().strip(),
                            input.major().strip(),
                            input.entryYear(),
                            input.studyType().strip(),
                            input.minCredits(),
                            input.notes())
                    .query(Long.class)
                    .single();
        } catch (DuplicateKeyException ex) {
            throw new DomainException(ErrorCode.CONFLICT, "版本编号已存在，请为新版本填写独立编号");
        }
    }

    long insertCategory(long version, Long parent, NewCategory c) {
        return db.sql(
                        """
                        INSERT INTO program_category(version_id,parent_id,name,min_credits,min_courses,notes)
                        VALUES(?,?,?,?,?,?) RETURNING id
                        """)
                .param(version)
                .param(parent)
                .param(c.name().strip())
                .param(c.minCredits())
                .param(c.minCourses())
                .param(c.notes())
                .query(Long.class)
                .single();
    }

    void insertPoolCourse(long version, long category, NewPoolCourse item) {
        int rows =
                db.sql(
                                """
                                INSERT INTO program_pool(version_id,category_id,course_id,required,credits,rule_note)
                                SELECT ?,?,id,?,?,? FROM course WHERE id=?
                                """)
                        .params(
                                version,
                                category,
                                item.required(),
                                item.credits(),
                                item.ruleNote().strip(),
                                item.courseId())
                        .update();
        if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "课程池中的课程不存在");
    }

    void bind(long student, long version) {
        int rows =
                db.sql(
                                """
                                INSERT INTO student_program(student_id,version_id) SELECT ?,id FROM program_version WHERE id=?
                                ON CONFLICT(student_id) DO UPDATE SET version_id=excluded.version_id
                                """)
                        .params(student, version)
                        .update();
        if (rows == 0) throw new DomainException(ErrorCode.NOT_FOUND, "培养方案版本不存在");
    }
}
