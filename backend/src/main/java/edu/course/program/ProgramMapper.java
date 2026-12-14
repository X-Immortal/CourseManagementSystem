package edu.course.program;

import static edu.course.program.ProgramModels.*;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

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
            SELECT c.id,c.version_id,c.name,t.path
            FROM program_category c JOIN program_category_tree t ON t.id=c.id
            ORDER BY c.version_id,t.depth,c.id
            """)
    List<CategoryOption> categoryOptions();

    @Select(
            """
            SELECT c.id,c.parent_id,c.name,t.path,t.depth,c.min_credits,c.min_courses,c.notes,
                   c.choice_mode,c.min_subgroups,c.requirement_level
            FROM program_category c JOIN program_category_tree t ON t.id=c.id
            WHERE c.version_id=#{versionId} ORDER BY t.depth,c.id
            """)
    List<Category> categories(long versionId);

    @Select(
            """
            SELECT p.course_id,p.category_id,c.code,c.name,c.credits AS catalog_credits,
                   p.required,p.credit_override,p.counts_toward_total,p.rule_note
            FROM program_pool p JOIN course c ON c.id=p.course_id
            WHERE p.version_id=#{versionId} ORDER BY p.category_id,c.code
            """)
    List<PoolCourse> pool(long versionId);

    @Select(
            """
            SELECT id,version_id,category_id,course_group_id,department,course_category,
                   exclude_department,credit_override,max_courses,max_credits,
                   counts_toward_total,rule_note
            FROM program_match_rule WHERE version_id=#{versionId} ORDER BY category_id,id
            """)
    List<MatchRule> rules(long versionId);

    @Select("SELECT id,code,name,description FROM course_group ORDER BY id")
    List<GroupRow> groups();

    @Select(
            """
            SELECT m.group_id,m.course_id,c.code,c.name,c.credits
            FROM course_group_member m JOIN course c ON c.id=m.course_id
            ORDER BY m.group_id,c.code
            """)
    List<GroupMemberRow> groupMembers();

    @Insert(
            """
            INSERT INTO program_pool(version_id,category_id,course_id,required,credit_override,counts_toward_total,rule_note)
            SELECT #{version},#{category},id,#{item.required},#{item.creditOverride},#{counts},#{ruleNote}
            FROM course WHERE id=#{item.courseId}
            """)
    int insertPoolCourse(
            @Param("version") long version,
            @Param("category") long category,
            @Param("item") NewPoolCourse item,
            @Param("counts") boolean counts,
            @Param("ruleNote") String ruleNote);

    @Insert(
            """
            INSERT INTO program_match_rule(version_id,category_id,course_group_id,department,course_category,
                exclude_department,credit_override,max_courses,max_credits,counts_toward_total,rule_note)
            VALUES(#{version},#{category},#{item.courseGroupId},#{department},#{categoryName},
                #{excludeDepartment},#{item.creditOverride},#{item.maxCourses},#{item.maxCredits},#{counts},#{ruleNote})
            """)
    int insertRule(
            @Param("version") long version,
            @Param("category") long category,
            @Param("item") NewRule item,
            @Param("department") String department,
            @Param("categoryName") String categoryName,
            @Param("excludeDepartment") String excludeDepartment,
            @Param("counts") boolean counts,
            @Param("ruleNote") String ruleNote);

    @Select("SELECT id FROM course_group WHERE code=#{code}")
    Long groupId(String code);

    @Select(
            value =
                    """
                    INSERT INTO course_group(code,name,description) VALUES(#{code},#{name},#{description})
                    RETURNING id
                    """,
            affectData = true)
    Long insertGroup(@Param("code") String code, @Param("name") String name, @Param("description") String description);

    @Update("UPDATE course_group SET name=#{name},description=#{description} WHERE id=#{id}")
    int updateGroup(@Param("id") long id, @Param("name") String name, @Param("description") String description);

    @Update("DELETE FROM course_group_member WHERE group_id=#{id}")
    int clearGroupMembers(long id);

    @Insert("INSERT INTO course_group_member(group_id,course_id) VALUES(#{group},#{course})")
    int insertGroupMember(@Param("group") long group, @Param("course") long course);

    @Insert(
            """
            INSERT INTO student_program(student_id,version_id) SELECT #{student},id FROM program_version WHERE id=#{version}
            ON CONFLICT(student_id) DO UPDATE SET version_id=excluded.version_id
            """)
    int bind(@Param("student") long student, @Param("version") long version);

    record GroupRow(long id, String code, String name, String description) {}

    record GroupMemberRow(long groupId, long courseId, String code, String name, java.math.BigDecimal credits) {}
}
