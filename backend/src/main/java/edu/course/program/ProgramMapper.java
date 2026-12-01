package edu.course.program;

import static edu.course.program.ProgramModels.*;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
interface ProgramMapper {
    @Select(
            """
            SELECT u.id,u.username,u.display_name,b.version_id FROM app_user u
            LEFT JOIN student_program b ON b.student_id=u.id WHERE role='STUDENT' ORDER BY u.username
            """)
    List<Student> students();

    @Select("SELECT id,code,name,credits FROM course ORDER BY code")
    List<Course> courses();

    @Select(
            """
            SELECT c.id,c.parent_id,c.name,t.path,t.depth,c.min_credits,c.min_courses,c.notes
            FROM program_category c JOIN program_category_tree t ON t.id=c.id
            WHERE c.version_id=#{versionId} ORDER BY c.id
            """)
    List<Category> categories(long versionId);

    @Select(
            """
            SELECT p.course_id,p.category_id,c.code,c.name,c.credits AS catalog_credits,
                   p.required,p.credits,p.rule_note
            FROM program_pool p JOIN course c ON c.id=p.course_id
            WHERE p.version_id=#{versionId} ORDER BY p.category_id,c.code
            """)
    List<PoolCourse> pool(long versionId);

    @Select(
            """
            SELECT b.version_id,v.code AS version_code,p.category_id,t.path AS category_path,
                   p.credits,p.rule_note
            FROM student_program b JOIN program_version v ON v.id=b.version_id
            LEFT JOIN program_pool p ON p.version_id=b.version_id AND p.course_id=#{courseId}
            LEFT JOIN program_category_tree t ON t.id=p.category_id WHERE b.student_id=#{studentId}
            """)
    Attribution attribution(@Param("studentId") long studentId, @Param("courseId") long courseId);

    @Insert(
            """
            INSERT INTO program_pool(version_id,category_id,course_id,required,credits,rule_note)
            SELECT #{version},#{category},id,#{item.required},#{item.credits},#{ruleNote}
            FROM course WHERE id=#{item.courseId}
            """)
    int insertPoolCourse(
            @Param("version") long version,
            @Param("category") long category,
            @Param("item") NewPoolCourse item,
            @Param("ruleNote") String ruleNote);

    @Insert(
            """
            INSERT INTO student_program(student_id,version_id) SELECT #{student},id FROM program_version WHERE id=#{version}
            ON CONFLICT(student_id) DO UPDATE SET version_id=excluded.version_id
            """)
    int bind(@Param("student") long student, @Param("version") long version);
}
