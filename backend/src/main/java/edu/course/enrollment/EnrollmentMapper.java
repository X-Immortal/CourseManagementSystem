package edu.course.enrollment;

import java.util.List;
import org.apache.ibatis.annotations.*;
import static edu.course.enrollment.EnrollmentModels.*;

@Mapper
interface EnrollmentMapper {
    @Select("""
        SELECT s.id,s.course_id,c.code,c.name,c.credits,c.department,c.category,c.description,
          s.class_code,u.display_name AS teacher,s.campus,s.capacity,
          (SELECT count(*) FROM enrollment r WHERE r.section_id=s.id AND r.active)::int AS occupied,
          s.required_major,s.required_year,s.add_deadline,s.drop_deadline,t.enrollment_opens AS opens,
          t.enrollment_closes AS closes,s.time_kind,s.status,s.syllabus,s.assessment,s.calendar,s.content_updated_at,e.source
        FROM section s JOIN course c ON c.id=s.course_id JOIN app_user u ON u.id=s.teacher_id
          JOIN term t ON t.id=s.term_id
          LEFT JOIN enrollment e ON e.section_id=s.id AND e.student_id=#{student} AND e.active
        WHERE s.term_id=#{term} AND s.status <> 'DRAFT'
        ORDER BY c.code,s.class_code
        """)
    List<Section> sections(long term, long student);

    @Select("""
        SELECT m.* FROM effective_meeting m JOIN section s ON s.id=m.section_id
        WHERE s.term_id=#{term} AND s.status<>'DRAFT'
        ORDER BY m.week,m.weekday,m.first_period,m.section_id
        """)
    List<Slot> slots(long term);

    @Select("""
        SELECT c.id,s.id AS section_id,k.name,c.kind,array_to_string(c.weeks,',') AS weeks,
          c.original_weekday AS weekday,c.original_first_period AS first_period,c.original_last_period AS last_period,c.original_room AS room,c.new_weekday,c.new_first_period,c.new_last_period,
          c.new_room,c.reason,c.decided_at,r.read_at IS NULL AS unread
        FROM teaching_change c JOIN meeting m ON c.meeting_id=m.id JOIN section s ON m.section_id=s.id
          JOIN course k ON k.id=s.course_id JOIN enrollment e ON e.section_id=s.id
          LEFT JOIN change_notice_read r ON r.change_id=c.id AND r.student_id=e.student_id
        WHERE c.status='PUBLISHED' AND e.active AND e.student_id=#{student} AND s.term_id=#{term}
        ORDER BY c.decided_at DESC,c.id DESC
        """)
    List<Notice> notices(long term,long student);

    @Insert("""
        INSERT INTO change_notice_read(change_id,student_id)
        SELECT c.id,e.student_id FROM teaching_change c JOIN meeting m ON c.meeting_id=m.id
          JOIN enrollment e ON e.section_id=m.section_id
        WHERE c.id=#{change} AND c.status='PUBLISHED' AND e.active AND e.student_id=#{student}
        ON CONFLICT DO NOTHING
        """)
    void markRead(long change, long student);

    @Select("""
        SELECT a.id,a.action,a.detail,a.occurred_at FROM activity a JOIN section s ON s.id=a.section_id
        WHERE a.actor_id=#{student} AND a.action IN ('ENROLL','DROP') AND s.term_id=#{term}
        ORDER BY a.occurred_at DESC,a.id DESC
        """)
    List<Event> events(long student, long term);

    @Select("SELECT t.id FROM term t JOIN section s ON s.term_id=t.id WHERE s.id=#{section} FOR SHARE OF t")
    Long lockTerm(long section);
    @Select("SELECT id FROM app_user WHERE id=#{id} FOR UPDATE")
    long lockStudent(long id);
    @Select("SELECT id FROM section WHERE id=#{id} FOR UPDATE")
    long lockSection(long id);
    @Insert("""
        INSERT INTO enrollment(student_id,section_id,source) VALUES(#{student},#{section},'SELF')
        ON CONFLICT(student_id,section_id) DO UPDATE SET active=true,source='SELF',updated_at=now()
        """)
    void enroll(long student,long section);
    @Update("UPDATE enrollment SET active=false,updated_at=now() WHERE student_id=#{student} AND section_id=#{section} AND active")
    void drop(long student,long section);
    @Insert("INSERT INTO activity(actor_id,action,section_id,subject_id,detail) VALUES(#{student},#{action},#{section},#{student},#{detail})")
    void log(long student,long section,String action,String detail);
}
