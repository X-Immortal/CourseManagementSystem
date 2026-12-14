package edu.course.progress;

import static edu.course.progress.ProgressModels.*;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Mapper
interface ProgressMapper {
    @Select("SELECT EXISTS(SELECT 1 FROM term WHERE id=#{term})")
    boolean termExists(long term);

    @Select("SELECT starts_on FROM term WHERE id=#{term}")
    LocalDate termStartsOn(long term);

    @Select("SELECT id,code,name,credits,department,category FROM course ORDER BY id")
    List<CourseInfo> allCourses();

    @Select(
            """
            SELECT r.id,r.term_id,r.course_id,t.starts_on AS term_starts_on,r.course_code,r.course_name,
                   r.term_name,r.class_code,r.score,r.grade_label,r.passed,r.catalog_credits,
                   r.version_code,r.category_id,r.category_path,r.recognized_credits,r.rule_note,
                   r.pending_reason,r.manual_category_id,r.manual_credits,r.manual_rule_note,
                   r.confirmed_name,r.confirmed_at,c.department AS course_department,
                   c.category AS course_category
            FROM course_result r JOIN term t ON t.id=r.term_id JOIN course c ON c.id=r.course_id
            WHERE r.student_id=#{student} AND r.status='CONFIRMED'
              AND (t.starts_on,t.id) <= (SELECT starts_on,id FROM term WHERE id=#{term})
            ORDER BY t.starts_on,t.id,r.id
            """)
    List<ConfirmedRow> confirmed(@Param("student") long student, @Param("term") long term);

    @Select(
            """
            SELECT s.id AS section_id,c.id AS course_id,c.code,c.name,s.class_code,c.credits,
                   coalesce(r.status='SUBMITTED',false) AS pending_confirmation,e.source
            FROM enrollment e JOIN section s ON s.id=e.section_id JOIN course c ON c.id=s.course_id
            LEFT JOIN course_result r ON r.term_id=s.term_id AND r.student_id=e.student_id AND r.course_id=s.course_id
            WHERE e.student_id=#{student} AND s.term_id=#{term} AND e.active
              AND r.status IS DISTINCT FROM 'CONFIRMED'
            ORDER BY c.code
            """)
    List<Studying> studying(@Param("student") long student, @Param("term") long term);

    @Select(
            """
            SELECT s.id,s.result_id,s.version_id,s.version_code,s.category_id,s.category_path,s.match_source,
                   s.recognized_credits,s.counts_toward_total,s.rule_note
            FROM result_recognition_snapshot s JOIN course_result r ON r.id=s.result_id
            WHERE r.student_id=#{student} ORDER BY s.result_id,s.id
            """)
    List<SnapshotRow> snapshots(long student);

    @Select(
            """
            SELECT s.course_id,s.term_id,t.name AS term_name,t.starts_on,count(*)::int AS sections
            FROM section s JOIN term t ON t.id=s.term_id
            WHERE s.status IN ('PUBLISHED','CLOSED')
            GROUP BY s.course_id,s.term_id,t.name,t.starts_on
            """)
    List<OfferingTermRow> offeringTerms();

    record ConfirmedRow(
            long id,
            long termId,
            long courseId,
            LocalDate termStartsOn,
            String courseCode,
            String courseName,
            String termName,
            String classCode,
            BigDecimal score,
            String gradeLabel,
            boolean passed,
            BigDecimal catalogCredits,
            String versionCode,
            Long categoryId,
            String categoryPath,
            BigDecimal recognizedCredits,
            String ruleNote,
            String pendingReason,
            Long manualCategoryId,
            BigDecimal manualCredits,
            String manualRuleNote,
            String confirmedName,
            OffsetDateTime confirmedAt,
            String courseDepartment,
            String courseCategory) {}

    record SnapshotRow(
            long id,
            long resultId,
            Long versionId,
            String versionCode,
            Long categoryId,
            String categoryPath,
            String matchSource,
            BigDecimal recognizedCredits,
            boolean countsTowardTotal,
            String ruleNote) {}

    record OfferingTermRow(
            long courseId,
            long termId,
            String termName,
            LocalDate startsOn,
            int sections) {}

    record CourseInfo(
            long id,
            String code,
            String name,
            BigDecimal credits,
            String department,
            String category) {}
}
