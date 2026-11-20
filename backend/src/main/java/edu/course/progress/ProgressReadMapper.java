package edu.course.progress;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ProgressReadMapper {

    class StudentRow {
        public Long id;
        public String username;
        public String displayName;
        public String major;
        public Integer entryYear;
    }

    class TermRow {
        public Long id;
        public String name;
    }

    class CourseRow {
        public Long id;
        public String code;
        public String name;
        public BigDecimal credits;
        public String department;
        public String category;
    }

    class CategoryCourseRow {
        public Long id;
        public Long categoryId;
        public Long programId;
        public Long courseId;
        public String courseCode;
        public String courseName;
        public BigDecimal catalogCredits;
        public String department;
        public Boolean isRequired;
        public BigDecimal recognizedCredits;
        public String recognitionRule;
    }

    class StudentEnrollmentRow {
        public Long enrollmentId;
        public Long sectionId;
        public Long termId;
        public String termName;
        public Long courseId;
        public String courseCode;
        public String courseName;
        public BigDecimal catalogCredits;
        public String classCode;
        public String campus;
        public String teacherName;
        public String enrollmentSource;
        public Long resultId;
        public String resultStatus;
    }

    class ResultDetailRow {
        public Long id;
        public Long studentId;
        public String studentUsername;
        public String studentName;
        public String studentMajor;
        public Integer studentEntryYear;
        public Long termId;
        public String termName;
        public Long courseId;
        public String courseCode;
        public String courseName;
        public Long sectionId;
        public String classCode;
        public String teacherName;
        public BigDecimal score;
        public String gradeLabel;
        public Boolean passed;
        public String status;
        public Long categoryId;
        public BigDecimal catalogCredits;
        public BigDecimal recognizedCredits;
        public String recognitionStatus;
        public String recognitionRule;
        public String pendingReason;
        public String teacherNote;
        public String reviewNote;
        public Long submittedBy;
        public Instant submittedAt;
        public Long confirmedBy;
        public String confirmedByName;
        public Instant confirmedAt;
        public Integer correctionCount;
    }

    class CorrectionLogRow {
        public Long id;
        public Long resultId;
        public BigDecimal prevScore;
        public BigDecimal newScore;
        public Boolean prevPassed;
        public Boolean newPassed;
        public BigDecimal prevRecognizedCredits;
        public BigDecimal newRecognizedCredits;
        public Long prevCategoryId;
        public Long newCategoryId;
        public String prevRecognitionStatus;
        public String newRecognitionStatus;
        public String prevRecognitionRule;
        public String newRecognitionRule;
        public String reason;
        public Long correctedBy;
        public String correctedByName;
        public Instant correctedAt;
    }

    class TeacherSectionRow {
        public Long sectionId;
        public Long termId;
        public String termName;
        public Long courseId;
        public String courseCode;
        public String courseName;
        public BigDecimal catalogCredits;
        public String classCode;
        public String campus;
        public String sectionStatus;
        public Long teacherId;
        public Integer enrolledCount;
        public Integer draftCount;
        public Integer submittedCount;
        public Integer confirmedCount;
        public Integer returnedCount;
    }

    class TeacherRosterRow {
        public Long studentId;
        public String studentUsername;
        public String studentName;
        public String major;
        public Integer entryYear;
        public String enrollmentSource;
        public Long resultId;
        public BigDecimal score;
        public String gradeLabel;
        public Boolean passed;
        public String status;
        public String teacherNote;
        public String reviewNote;
        public Instant submittedAt;
        public Instant confirmedAt;
        public BigDecimal recognizedCredits;
    }

    @Select("""
            SELECT id, username, display_name, major, entry_year
            FROM app_user
            WHERE id = #{userId} AND role = 'STUDENT'
            """)
    StudentRow findStudent(@Param("userId") Long userId);

    @Select("""
            SELECT id, username, display_name, major, entry_year
            FROM app_user
            WHERE role = 'STUDENT'
            ORDER BY id
            """)
    List<StudentRow> listStudents();

    @Select("""
            SELECT id, name
            FROM term
            ORDER BY id DESC
            """)
    List<TermRow> listTerms();

    @Select("""
            SELECT id, code, name, credits, department, category
            FROM course
            ORDER BY code, id
            """)
    List<CourseRow> listCourses();

    @Select("""
            SELECT id, code, name, credits, department, category
            FROM course
            WHERE id = #{courseId}
            """)
    CourseRow findCourse(@Param("courseId") Long courseId);

    @Select("""
            SELECT pcc.id, pcc.category_id, pc.program_id, pcc.course_id,
                   c.code AS course_code, c.name AS course_name, c.credits AS catalog_credits,
                   c.department, pcc.is_required, pcc.recognized_credits, pcc.recognition_rule
            FROM program_category_course pcc
            JOIN program_category pc ON pc.id = pcc.category_id
            JOIN course c ON c.id = pcc.course_id
            WHERE pc.program_id = #{programId}
            ORDER BY pc.sort_order, pc.id, pcc.is_required DESC, c.code
            """)
    List<CategoryCourseRow> listProgramCategoryCourses(@Param("programId") Long programId);

    @Select("""
            SELECT pcc.id, pcc.category_id, pc.program_id, pcc.course_id,
                   c.code AS course_code, c.name AS course_name, c.credits AS catalog_credits,
                   c.department, pcc.is_required, pcc.recognized_credits, pcc.recognition_rule
            FROM program_category_course pcc
            JOIN program_category pc ON pc.id = pcc.category_id
            JOIN course c ON c.id = pcc.course_id
            ORDER BY pc.program_id, pc.id, c.code
            """)
    List<CategoryCourseRow> listAllCategoryCourses();

    @Select("""
            SELECT e.id AS enrollment_id, e.section_id, s.term_id, t.name AS term_name,
                   s.course_id, c.code AS course_code, c.name AS course_name, c.credits AS catalog_credits,
                   s.class_code, s.campus, u.display_name AS teacher_name, e.source AS enrollment_source,
                   cr.id AS result_id, cr.status AS result_status
            FROM enrollment e
            JOIN section s ON s.id = e.section_id
            JOIN term t ON t.id = s.term_id
            JOIN course c ON c.id = s.course_id
            JOIN app_user u ON u.id = s.teacher_id
            LEFT JOIN course_result cr ON cr.student_id = e.student_id AND cr.section_id = e.section_id
            WHERE e.student_id = #{studentId} AND e.active = true
            ORDER BY s.term_id DESC, c.code, s.class_code
            """)
    List<StudentEnrollmentRow> listActiveStudentEnrollments(@Param("studentId") Long studentId);

    @Select("""
            SELECT cr.id, cr.student_id, su.username AS student_username, su.display_name AS student_name,
                   su.major AS student_major, su.entry_year AS student_entry_year,
                   cr.term_id, t.name AS term_name, cr.course_id, c.code AS course_code, c.name AS course_name,
                   cr.section_id, s.class_code, tu.display_name AS teacher_name,
                   cr.score, cr.grade_label, cr.passed, cr.status, cr.category_id,
                   cr.catalog_credits, cr.recognized_credits, cr.recognition_status,
                   cr.recognition_rule, cr.pending_reason, cr.teacher_note, cr.review_note,
                   cr.submitted_by, cr.submitted_at, cr.confirmed_by, cu.display_name AS confirmed_by_name,
                   cr.confirmed_at,
                   (SELECT count(*)::int FROM course_result_correction crc WHERE crc.result_id = cr.id) AS correction_count
            FROM course_result cr
            JOIN app_user su ON su.id = cr.student_id
            JOIN term t ON t.id = cr.term_id
            JOIN course c ON c.id = cr.course_id
            LEFT JOIN section s ON s.id = cr.section_id
            LEFT JOIN app_user tu ON tu.id = COALESCE(s.teacher_id, cr.submitted_by)
            LEFT JOIN app_user cu ON cu.id = cr.confirmed_by
            WHERE cr.student_id = #{studentId}
            ORDER BY cr.term_id ASC, cr.confirmed_at ASC NULLS LAST, cr.id ASC
            """)
    List<ResultDetailRow> listStudentResults(@Param("studentId") Long studentId);

    @Select("""
            SELECT cr.id, cr.student_id, su.username AS student_username, su.display_name AS student_name,
                   su.major AS student_major, su.entry_year AS student_entry_year,
                   cr.term_id, t.name AS term_name, cr.course_id, c.code AS course_code, c.name AS course_name,
                   cr.section_id, s.class_code, tu.display_name AS teacher_name,
                   cr.score, cr.grade_label, cr.passed, cr.status, cr.category_id,
                   cr.catalog_credits, cr.recognized_credits, cr.recognition_status,
                   cr.recognition_rule, cr.pending_reason, cr.teacher_note, cr.review_note,
                   cr.submitted_by, cr.submitted_at, cr.confirmed_by, cu.display_name AS confirmed_by_name,
                   cr.confirmed_at,
                   (SELECT count(*)::int FROM course_result_correction crc WHERE crc.result_id = cr.id) AS correction_count
            FROM course_result cr
            JOIN app_user su ON su.id = cr.student_id
            JOIN term t ON t.id = cr.term_id
            JOIN course c ON c.id = cr.course_id
            LEFT JOIN section s ON s.id = cr.section_id
            LEFT JOIN app_user tu ON tu.id = COALESCE(s.teacher_id, cr.submitted_by)
            LEFT JOIN app_user cu ON cu.id = cr.confirmed_by
            WHERE (CAST(#{status} AS text) IS NULL OR cr.status = #{status})
              AND (CAST(#{termId} AS bigint) IS NULL OR cr.term_id = #{termId})
              AND (CAST(#{studentId} AS bigint) IS NULL OR cr.student_id = #{studentId})
              AND (CAST(#{keyword} AS text) IS NULL OR c.code ILIKE '%' || #{keyword} || '%' OR c.name ILIKE '%' || #{keyword} || '%' OR su.display_name ILIKE '%' || #{keyword} || '%' OR su.username ILIKE '%' || #{keyword} || '%')
            ORDER BY CASE cr.status WHEN 'SUBMITTED' THEN 0 WHEN 'RETURNED' THEN 1 WHEN 'CONFIRMED' THEN 2 ELSE 3 END,
                     cr.updated_at DESC, cr.id DESC
            """)
    List<ResultDetailRow> listAdminResults(
            @Param("status") String status,
            @Param("termId") Long termId,
            @Param("studentId") Long studentId,
            @Param("keyword") String keyword);

    @Select("""
            SELECT cr.id, cr.student_id, su.username AS student_username, su.display_name AS student_name,
                   su.major AS student_major, su.entry_year AS student_entry_year,
                   cr.term_id, t.name AS term_name, cr.course_id, c.code AS course_code, c.name AS course_name,
                   cr.section_id, s.class_code, tu.display_name AS teacher_name,
                   cr.score, cr.grade_label, cr.passed, cr.status, cr.category_id,
                   cr.catalog_credits, cr.recognized_credits, cr.recognition_status,
                   cr.recognition_rule, cr.pending_reason, cr.teacher_note, cr.review_note,
                   cr.submitted_by, cr.submitted_at, cr.confirmed_by, cu.display_name AS confirmed_by_name,
                   cr.confirmed_at,
                   (SELECT count(*)::int FROM course_result_correction crc WHERE crc.result_id = cr.id) AS correction_count
            FROM course_result cr
            JOIN app_user su ON su.id = cr.student_id
            JOIN term t ON t.id = cr.term_id
            JOIN course c ON c.id = cr.course_id
            LEFT JOIN section s ON s.id = cr.section_id
            LEFT JOIN app_user tu ON tu.id = COALESCE(s.teacher_id, cr.submitted_by)
            LEFT JOIN app_user cu ON cu.id = cr.confirmed_by
            WHERE cr.id = #{resultId}
            """)
    ResultDetailRow findResultDetail(@Param("resultId") Long resultId);

    @Select("""
            SELECT crc.id, crc.result_id, crc.prev_score, crc.new_score, crc.prev_passed, crc.new_passed,
                   crc.prev_recognized_credits, crc.new_recognized_credits,
                   crc.prev_category_id, crc.new_category_id,
                   crc.prev_recognition_status, crc.new_recognition_status,
                   crc.prev_recognition_rule, crc.new_recognition_rule,
                   crc.reason, crc.corrected_by, u.display_name AS corrected_by_name, crc.corrected_at
            FROM course_result_correction crc
            JOIN app_user u ON u.id = crc.corrected_by
            WHERE crc.result_id = #{resultId}
            ORDER BY crc.corrected_at DESC, crc.id DESC
            """)
    List<CorrectionLogRow> listResultCorrections(@Param("resultId") Long resultId);

    @Select("""
            SELECT s.id AS section_id, s.term_id, t.name AS term_name,
                   s.course_id, c.code AS course_code, c.name AS course_name, c.credits AS catalog_credits,
                   s.class_code, s.campus, s.status AS section_status, s.teacher_id,
                   count(e.id)::int AS enrolled_count,
                   count(cr.id) FILTER (WHERE cr.status = 'DRAFT')::int AS draft_count,
                   count(cr.id) FILTER (WHERE cr.status = 'SUBMITTED')::int AS submitted_count,
                   count(cr.id) FILTER (WHERE cr.status = 'CONFIRMED')::int AS confirmed_count,
                   count(cr.id) FILTER (WHERE cr.status = 'RETURNED')::int AS returned_count
            FROM section s
            JOIN term t ON t.id = s.term_id
            JOIN course c ON c.id = s.course_id
            LEFT JOIN enrollment e ON e.section_id = s.id AND e.active = true
            LEFT JOIN course_result cr ON cr.section_id = s.id AND cr.student_id = e.student_id
            WHERE s.teacher_id = #{teacherId}
              AND (CAST(#{termId} AS bigint) IS NULL OR s.term_id = #{termId})
            GROUP BY s.id, s.term_id, t.name, s.course_id, c.code, c.name, c.credits,
                     s.class_code, s.campus, s.status, s.teacher_id
            ORDER BY s.term_id DESC, c.code, s.class_code
            """)
    List<TeacherSectionRow> listTeacherSections(@Param("teacherId") Long teacherId, @Param("termId") Long termId);

    @Select("""
            SELECT s.id AS section_id, s.term_id, t.name AS term_name,
                   s.course_id, c.code AS course_code, c.name AS course_name, c.credits AS catalog_credits,
                   s.class_code, s.campus, s.status AS section_status, s.teacher_id,
                   count(e.id)::int AS enrolled_count,
                   count(r.id) FILTER (WHERE r.status='DRAFT')::int AS draft_count,
                   count(r.id) FILTER (WHERE r.status='SUBMITTED')::int AS submitted_count,
                   count(r.id) FILTER (WHERE r.status='CONFIRMED')::int AS confirmed_count,
                   count(r.id) FILTER (WHERE r.status='RETURNED')::int AS returned_count
            FROM section s
            JOIN term t ON t.id = s.term_id
            JOIN course c ON c.id = s.course_id
            LEFT JOIN enrollment e ON e.section_id=s.id AND e.active
            LEFT JOIN course_result r ON r.section_id=s.id AND r.student_id=e.student_id
            WHERE s.id = #{sectionId}
            GROUP BY s.id,t.name,c.id
            """)
    TeacherSectionRow findSection(@Param("sectionId") Long sectionId);

    @Select("""
            SELECT e.student_id, u.username AS student_username, u.display_name AS student_name,
                   u.major, u.entry_year, e.source AS enrollment_source,
                   cr.id AS result_id, cr.score, cr.grade_label, cr.passed,
                   COALESCE(cr.status, 'NOT_ENTERED') AS status,
                   cr.teacher_note, cr.review_note, cr.submitted_at, cr.confirmed_at, cr.recognized_credits
            FROM enrollment e
            JOIN app_user u ON u.id = e.student_id
            LEFT JOIN course_result cr ON cr.section_id = e.section_id AND cr.student_id = e.student_id
            WHERE e.section_id = #{sectionId} AND e.active = true
            ORDER BY u.username, u.id
            """)
    List<TeacherRosterRow> listSectionRoster(@Param("sectionId") Long sectionId);
}
