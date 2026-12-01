package edu.course.progress;

import static edu.course.progress.ProgressModels.*;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
interface ProgressMapper {
    @Select("SELECT EXISTS(SELECT 1 FROM term WHERE id=#{term})")
    boolean termExists(long term);

    @Select(
            """
            SELECT r.id,r.course_id,r.course_code,r.course_name,r.term_name,r.class_code,
                   r.score,r.grade_label,r.passed,r.catalog_credits,r.recognized_credits,
                   r.version_code,r.category_id,r.category_path,r.rule_note,r.pending_reason,
                   r.confirmed_name,r.confirmed_at,r.recognition
            FROM recognized_result r JOIN term t ON t.id=r.term_id JOIN term cutoff ON cutoff.id=#{term}
            WHERE r.student_id=#{student} AND (t.starts_on,t.id)<=(cutoff.starts_on,cutoff.id)
            ORDER BY t.starts_on DESC,t.id DESC,r.course_code
            """)
    List<Confirmed> confirmed(@Param("student") long student, @Param("term") long term);

    @Select(
            """
            SELECT s.id AS section_id,c.id AS course_id,c.code,c.name,s.class_code,c.credits,
                   coalesce(r.status='SUBMITTED',false) AS pending_confirmation
            FROM enrollment e JOIN section s ON s.id=e.section_id JOIN course c ON c.id=s.course_id
            LEFT JOIN course_result r ON r.term_id=s.term_id AND r.student_id=e.student_id AND r.course_id=s.course_id
            WHERE e.student_id=#{student} AND s.term_id=#{term} AND e.active AND r.status IS DISTINCT FROM 'CONFIRMED'
            ORDER BY c.code
            """)
    List<Studying> studying(@Param("student") long student, @Param("term") long term);
}
