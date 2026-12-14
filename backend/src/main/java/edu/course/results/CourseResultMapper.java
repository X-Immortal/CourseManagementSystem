package edu.course.results;

import static edu.course.results.ResultModels.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import edu.course.program.ProgramModels.Attribution;
import edu.course.progress.ProgressModels.Snapshot;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

@Mapper
interface CourseResultMapper extends BaseMapper<CourseResultEntity> {
    default Long findStudentId(long id) {
        var row =
                selectOne(
                        Wrappers.<CourseResultEntity>lambdaQuery()
                                .select(CourseResultEntity::getStudentId)
                                .eq(CourseResultEntity::getId, id));
        return row == null ? null : row.studentId;
    }

    default boolean existsConfirmedForStudent(long id, long studentId) {
        return exists(
                Wrappers.<CourseResultEntity>lambdaQuery()
                        .eq(CourseResultEntity::getId, id)
                        .eq(CourseResultEntity::getStudentId, studentId)
                        .eq(CourseResultEntity::getStatus, Status.CONFIRMED));
    }

    default void recognize(
            long id,
            Long versionId,
            String versionCode,
            Long categoryId,
            String categoryPath,
            BigDecimal recognizedCredits,
            String ruleNote,
            String pendingReason,
            Long manualCategoryId,
            BigDecimal manualCredits,
            String manualRuleNote) {
        update(
                null,
                Wrappers.<CourseResultEntity>lambdaUpdate()
                        .eq(CourseResultEntity::getId, id)
                        .set(CourseResultEntity::getVersionId, versionId)
                        .set(CourseResultEntity::getVersionCode, versionCode)
                        .set(CourseResultEntity::getCategoryId, categoryId)
                        .set(CourseResultEntity::getCategoryPath, categoryPath)
                        .set(CourseResultEntity::getRecognizedCredits, recognizedCredits)
                        .set(CourseResultEntity::getRuleNote, ruleNote)
                        .set(CourseResultEntity::getPendingReason, pendingReason)
                        .set(CourseResultEntity::getManualCategoryId, manualCategoryId)
                        .set(CourseResultEntity::getManualCredits, manualCredits)
                        .set(CourseResultEntity::getManualRuleNote, manualRuleNote));
    }

    @Select(
            """
            SELECT id,manual_category_id,manual_credits,manual_rule_note,pending_reason
            FROM course_result WHERE id=#{id}
            """)
    ManualRow manual(long id);

    @Insert(
            """
            INSERT INTO result_recognition_snapshot(result_id,version_id,version_code,category_id,
                category_path,match_source,recognized_credits,counts_toward_total,rule_note)
            VALUES(#{result},#{s.versionId},#{s.versionCode},#{s.categoryId},#{s.categoryPath},
                #{s.matchSource},#{s.recognizedCredits},#{s.countsTowardTotal},#{s.ruleNote})
            """)
    int insertSnapshot(@Param("result") long result, @Param("s") Snapshot snapshot);

    @org.apache.ibatis.annotations.Delete(
            "DELETE FROM result_recognition_snapshot WHERE result_id=#{result}")
    int clearSnapshots(long result);

    record ManualRow(
            long id,
            Long manualCategoryId,
            BigDecimal manualCredits,
            String manualRuleNote,
            String pendingReason) {}

    default void sendBack(long id, String reason) {
        update(
                null,
                Wrappers.<CourseResultEntity>lambdaUpdate()
                        .eq(CourseResultEntity::getId, id)
                        .set(CourseResultEntity::getStatus, Status.RETURNED)
                        .set(CourseResultEntity::getReviewNote, reason.strip()));
    }

    default void correctGrade(long id, Grade g) {
        update(
                null,
                Wrappers.<CourseResultEntity>lambdaUpdate()
                        .eq(CourseResultEntity::getId, id)
                        .set(CourseResultEntity::getScore, g.score())
                        .set(CourseResultEntity::getGradeLabel, g.gradeLabel())
                        .set(CourseResultEntity::getPassed, g.passed()));
    }

    @Select(
            """
            SELECT s.course_id FROM enrollment e JOIN section s ON s.id=e.section_id
            WHERE e.section_id=#{section} AND e.student_id=#{student} AND e.active
            """)
    Long enrolledCourse(@Param("section") long section, @Param("student") long student);

    @Select(
            value =
                    """
                    INSERT INTO course_result(student_id,term_id,course_id,section_id,score,grade_label,passed,status)
                    VALUES(#{student},#{term},#{course},#{section},#{grade.score},#{grade.gradeLabel},#{grade.passed},#{status})
                    ON CONFLICT(student_id,term_id,course_id) DO UPDATE
                    SET section_id=excluded.section_id,score=excluded.score,grade_label=excluded.grade_label,
                        passed=excluded.passed,status=excluded.status,review_note=''
                    WHERE course_result.status IN ('DRAFT','RETURNED') OR (#{direct} AND course_result.status='SUBMITTED')
                    RETURNING id
                    """,
            affectData = true)
    Long writeGrade(
            @Param("student") long student,
            @Param("term") long term,
            @Param("course") long course,
            @Param("section") Long section,
            @Param("grade") Grade grade,
            @Param("status") Status status,
            @Param("direct") boolean direct);

    @Select("SELECT EXISTS(SELECT 1 FROM course WHERE id=#{course})")
    boolean courseExists(long course);

    @Select(
            """
            SELECT s.id FROM enrollment e JOIN section s ON s.id=e.section_id
            WHERE e.active AND e.student_id=#{student} AND s.term_id=#{term} AND s.course_id=#{course}
            """)
    Long enrolledSection(
            @Param("student") long student, @Param("term") long term, @Param("course") long course);

    @Select(
            "SELECT id,student_id,term_id,course_id,section_id,status FROM course_result WHERE"
                + " id=#{id} FOR UPDATE")
    Key lockResult(long id);

    @Update(
            """
            UPDATE course_result r SET status='CONFIRMED',course_code=c.code,course_name=c.name,
                term_name=t.name,class_code=(SELECT class_code FROM section WHERE id=r.section_id),
                catalog_credits=c.credits,confirmed_by=u.id,confirmed_name=u.display_name,confirmed_at=now()
            FROM course c,term t,app_user u WHERE c.id=r.course_id AND t.id=r.term_id AND u.id=#{admin} AND r.id=#{id}
            """)
    void confirm(@Param("id") long id, @Param("admin") long admin);

    @Select("SELECT to_jsonb(r)::text FROM course_result r WHERE id=#{id}")
    String snapshot(long id);

    @Select(
            """
            SELECT (to_jsonb(r) || jsonb_build_object('snapshots',
                coalesce((SELECT jsonb_agg(to_jsonb(s) ORDER BY s.id)
                          FROM result_recognition_snapshot s WHERE s.result_id=r.id), '[]'::jsonb)))::text
            FROM course_result r WHERE r.id=#{id}
            """)
    String snapshotWithSnapshots(long id);

    @Select(
            """
            SELECT id,version_id,version_code,category_id,category_path,match_source,
                   recognized_credits,counts_toward_total,rule_note
            FROM result_recognition_snapshot WHERE result_id=#{result} ORDER BY id
            """)
    List<Snapshot> snapshotsForResult(long result);

    @Insert(
            """
            INSERT INTO result_correction(result_id,before_value,after_value,reason,corrected_by,corrected_name)
            SELECT r.id,#{before}::jsonb,#{after}::jsonb,#{reason},u.id,u.display_name
            FROM course_result r JOIN app_user u ON u.id=#{admin}
            WHERE r.id=#{id}
            """)
    void appendCorrection(
            @Param("id") long id,
            @Param("admin") long admin,
            @Param("before") String before,
            @Param("after") String after,
            @Param("reason") String reason);

    @Select(
            """
            SELECT s.id,c.code,c.name,s.class_code FROM section s JOIN course c ON c.id=s.course_id
            WHERE s.teacher_id=#{teacher} AND s.term_id=#{term} AND s.status IN ('PUBLISHED','CLOSED')
            ORDER BY c.code,s.class_code
            """)
    List<Section> sections(@Param("teacher") long teacher, @Param("term") long term);

    @Select(
            """
            SELECT EXISTS(SELECT 1 FROM section WHERE id=#{section} AND teacher_id=#{teacher} AND status IN ('PUBLISHED','CLOSED'))
            """)
    boolean isTeacherForSection(@Param("teacher") long teacher, @Param("section") long section);

    @Select(
            """
            SELECT e.student_id,u.username,u.display_name AS student_name,r.id AS result_id,r.status,
                   r.score,r.grade_label,r.passed,r.review_note
            FROM enrollment e JOIN section s ON s.id=e.section_id JOIN app_user u ON u.id=e.student_id
            LEFT JOIN course_result r ON r.student_id=e.student_id AND r.term_id=s.term_id AND r.course_id=s.course_id
            WHERE e.active AND s.id=#{section} AND s.teacher_id=#{teacher} ORDER BY u.username
            """)
    List<Roster> roster(@Param("teacher") long teacher, @Param("section") long section);

    @Select(
            """
            SELECT r.id,r.student_id,u.display_name AS student_name,r.course_id,
                   coalesce(r.course_code,c.code) AS course_code,coalesce(r.course_name,c.name) AS course_name,
                   r.section_id,coalesce(r.class_code,s.class_code) AS class_code,
                   r.status,r.score,r.grade_label,r.passed,r.review_note,
                   r.version_code,r.category_path,r.recognized_credits,r.rule_note,r.pending_reason,
                   r.confirmed_name,r.confirmed_at
            FROM course_result r JOIN app_user u ON u.id=r.student_id JOIN course c ON c.id=r.course_id
            LEFT JOIN section s ON s.id=r.section_id WHERE r.term_id=#{term}
            ORDER BY CASE WHEN r.status='SUBMITTED' THEN 0 ELSE 1 END,u.username,c.code
            """)
    List<Entry> entries(long term);

    @Select(
            """
            SELECT id,result_id,(before_value->>'score')::numeric AS before_score,before_value->>'grade_label' AS before_grade,
            (before_value->>'passed')::boolean AS before_passed,(before_value->>'recognized_credits')::numeric AS before_credits,
            before_value->>'version_code' AS before_version,before_value->>'category_path' AS before_category,before_value->>'rule_note' AS before_rule,
            before_value->>'pending_reason' AS before_pending,
            (after_value->>'score')::numeric AS after_score,after_value->>'grade_label' AS after_grade,
            (after_value->>'passed')::boolean AS after_passed,(after_value->>'recognized_credits')::numeric AS after_credits,
            after_value->>'version_code' AS after_version,after_value->>'category_path' AS after_category,after_value->>'rule_note' AS after_rule,
            after_value->>'pending_reason' AS after_pending,reason,corrected_name,corrected_at
            FROM result_correction WHERE result_id=#{result} ORDER BY id DESC
            """)
    List<Change> history(long result);
}
