package edu.course.catalog;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SectionMapper extends BaseMapper<Section> {

    @Select("""
            <script>
            SELECT s.id, s.course_id, c.code AS course_code, c.name AS course_name, c.credits,
                   c.department, c.category, c.description AS course_description,
                   s.term_id, t.name AS term_name,
                   s.teacher_id, u.username AS teacher_username, u.display_name AS teacher_name,
                   s.class_code, s.campus, s.capacity,
                   COALESCE(e.enrolled_count, 0) AS enrolled_count,
                   s.required_major, s.required_year, s.add_deadline, s.drop_deadline,
                   s.time_kind, s.status, s.syllabus, s.assessment, s.calendar, s.content_updated_at
            FROM section s
            JOIN course c ON c.id = s.course_id
            JOIN term t ON t.id = s.term_id
            JOIN app_user u ON u.id = s.teacher_id
            LEFT JOIN (
                SELECT section_id, COUNT(*) AS enrolled_count
                FROM enrollment
                WHERE active = true
                GROUP BY section_id
            ) e ON e.section_id = s.id
            <where>
                <if test="sectionId != null">
                    AND s.id = #{sectionId}
                </if>
                <if test="termId != null">
                    AND s.term_id = #{termId}
                </if>
                <if test="teacherId != null">
                    AND s.teacher_id = #{teacherId}
                </if>
                <if test="status != null and status != ''">
                    AND s.status = #{status}
                </if>
                <if test="keyword != null and keyword != ''">
                    AND (c.code ILIKE CONCAT('%', #{keyword}, '%')
                      OR c.name ILIKE CONCAT('%', #{keyword}, '%')
                      OR s.class_code ILIKE CONCAT('%', #{keyword}, '%')
                      OR u.display_name ILIKE CONCAT('%', #{keyword}, '%')
                      OR s.campus ILIKE CONCAT('%', #{keyword}, '%'))
                </if>
            </where>
            ORDER BY t.starts_on DESC, c.code ASC, s.class_code ASC, s.id ASC
            </script>
            """)
    List<SectionRow> selectSectionRows(
            @Param("sectionId") Long sectionId,
            @Param("termId") Long termId,
            @Param("teacherId") Long teacherId,
            @Param("status") String status,
            @Param("keyword") String keyword
    );

    @Select("SELECT COUNT(*) FROM enrollment WHERE section_id = #{sectionId} AND active = true")
    int countActiveEnrollments(@Param("sectionId") long sectionId);

    @Select("""
            <script>
            SELECT e.student_id, u.username, u.display_name, u.major, u.entry_year, e.source, e.updated_at
            FROM enrollment e
            JOIN app_user u ON u.id = e.student_id
            WHERE e.section_id = #{sectionId} AND e.active = true
            <if test="keyword != null and keyword != ''">
                AND (u.username ILIKE CONCAT('%', #{keyword}, '%')
                  OR u.display_name ILIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="source != null and source != ''">
                AND e.source = #{source}
            </if>
            <if test="major != null and major != ''">
                AND u.major = #{major}
            </if>
            <if test="entryYear != null">
                AND u.entry_year = #{entryYear}
            </if>
            ORDER BY e.source ASC, u.entry_year DESC NULLS LAST, u.username ASC
            </script>
            """)
    List<RosterRow> selectActiveRoster(
            @Param("sectionId") long sectionId,
            @Param("keyword") String keyword,
            @Param("source") String source,
            @Param("major") String major,
            @Param("entryYear") Integer entryYear
    );

    @Update("UPDATE enrollment SET active = false, updated_at = now() WHERE section_id = #{sectionId} AND active = true")
    int deactivateEnrollmentsBySection(@Param("sectionId") long sectionId);

    class SectionRow {
        public long id;
        public long courseId;
        public String courseCode;
        public String courseName;
        public BigDecimal credits;
        public String department;
        public String category;
        public String courseDescription;
        public long termId;
        public String termName;
        public long teacherId;
        public String teacherUsername;
        public String teacherName;
        public String classCode;
        public String campus;
        public int capacity;
        public int enrolledCount;
        public String requiredMajor;
        public Integer requiredYear;
        public Instant addDeadline;
        public Instant dropDeadline;
        public CatalogEnums.TimeKind timeKind;
        public CatalogEnums.SectionStatus status;
        public String syllabus;
        public String assessment;
        public String calendar;
        public Instant contentUpdatedAt;
    }

    class RosterRow {
        public long studentId;
        public String username;
        public String displayName;
        public String major;
        public Integer entryYear;
        public CatalogEnums.EnrollmentSource source;
        public Instant updatedAt;
    }
}
