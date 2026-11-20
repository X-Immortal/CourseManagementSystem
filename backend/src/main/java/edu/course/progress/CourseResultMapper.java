package edu.course.progress;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Insert;

@Mapper
public interface CourseResultMapper extends BaseMapper<CourseResult> {
    @Select("SELECT id FROM section WHERE id=#{id} FOR UPDATE")
    Long lockSection(long id);

    @Select("SELECT id FROM app_user WHERE id=#{id} FOR UPDATE")
    Long lockStudent(long id);

    @Select("SELECT * FROM course_result WHERE id=#{id} FOR UPDATE")
    CourseResult lockResult(long id);

    @Select("""
        SELECT EXISTS(SELECT 1 FROM course_result r JOIN term t ON t.id=r.term_id
          WHERE r.student_id=#{student} AND r.course_id=#{course} AND r.status='CONFIRMED' AND r.passed
            AND r.recognition_status='NORMAL' AND r.category_id IS NOT NULL
            AND t.starts_on < (SELECT starts_on FROM term WHERE id=#{term}))
        """)
    boolean alreadyEarned(long student, long course, long term);

    @Insert("INSERT INTO activity(actor_id,action,section_id,subject_id,detail) VALUES(#{actor},#{action},#{section},#{student},#{detail})")
    void log(long actor, String action, Long section, long student, String detail);
}
