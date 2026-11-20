package edu.course.catalog;

import java.math.BigDecimal;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface CourseMapper extends BaseMapper<Course> {

    @Select("""
            <script>
            SELECT c.id, c.code, c.name, c.credits, c.department, c.category, c.description,
                   COUNT(s.id) AS section_count
            FROM course c
            LEFT JOIN section s ON s.course_id = c.id
            <where>
                <if test="keyword != null and keyword != ''">
                    AND (c.code ILIKE CONCAT('%', #{keyword}, '%')
                      OR c.name ILIKE CONCAT('%', #{keyword}, '%')
                      OR c.description ILIKE CONCAT('%', #{keyword}, '%'))
                </if>
                <if test="department != null and department != ''">
                    AND c.department = #{department}
                </if>
                <if test="category != null and category != ''">
                    AND c.category = #{category}
                </if>
            </where>
            GROUP BY c.id
            ORDER BY c.code ASC, c.id ASC
            </script>
            """)
    List<CourseRow> searchCourses(
            @Param("keyword") String keyword,
            @Param("department") String department,
            @Param("category") String category
    );

    class CourseRow {
        public long id;
        public String code;
        public String name;
        public BigDecimal credits;
        public String department;
        public String category;
        public String description;
        public int sectionCount;
    }
}
