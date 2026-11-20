package edu.course.workspace;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import edu.course.workspace.WorkspaceContextController.TermContext;

@Mapper
interface WorkspaceContextMapper {
    @Select("""
        SELECT t.id AS term_id,t.name AS term_name,
          (SELECT p.name FROM program p WHERE p.major=u.major AND p.entry_year=u.entry_year AND p.is_active
             ORDER BY (p.study_type='主修') DESC,p.id LIMIT 1) AS program,
          CASE WHEN u.role='STUDENT' THEN 0 ELSE (SELECT count(*) FROM teaching_change c
             JOIN meeting m ON m.id=c.meeting_id JOIN section s ON s.id=m.section_id
             WHERE s.term_id=t.id AND c.status='PENDING' AND (u.role='ADMIN' OR s.teacher_id=u.id)) END::int AS changes,
          CASE WHEN u.role='ADMIN' THEN (SELECT count(*) FROM course_result r WHERE r.term_id=t.id AND r.status='SUBMITTED')
            WHEN u.role='TEACHER' THEN (SELECT count(*) FROM section s JOIN enrollment e ON e.section_id=s.id AND e.active
              LEFT JOIN course_result r ON r.section_id=s.id AND r.student_id=e.student_id
              WHERE s.term_id=t.id AND s.teacher_id=u.id AND coalesce(r.status,'DRAFT') IN ('DRAFT','RETURNED'))
            ELSE 0 END::int AS results
        FROM app_user u JOIN term t ON t.id=coalesce(#{termId},(SELECT id FROM term ORDER BY starts_on DESC,id DESC LIMIT 1))
        WHERE u.id=#{user}
        """)
    TermContext context(long user, Long termId);
}
