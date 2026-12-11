package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import edu.course.academic.EnrollmentSource;
import edu.course.results.ResultModels.Recognition;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.OffsetDateTime;
import java.util.List;

@Mapper
interface EnrollmentMapper extends BaseMapper<EnrollmentEntity> {
    final class SearchFilter {
        public final long termId;
        public final String keyword;
        public final String code;
        public final String name;
        public final String teacher;
        public final String campus;
        public final String department;
        public final String category;
        public final Long categoryId;
        public final Long courseId;
        public final Integer week;
        public final Integer weekday;
        public final Integer period;
        public final Integer firstPeriod;
        public final Integer lastPeriod;
        public final boolean hideFull;
        public final boolean hideConflict;

        SearchFilter(Search q) {
            this.termId = q.termId();
            this.keyword = clean(q.keyword());
            this.code = clean(q.code());
            this.name = clean(q.name());
            this.teacher = clean(q.teacher());
            this.campus = clean(q.campus());
            this.department = clean(q.department());
            this.category = clean(q.category());
            this.categoryId = q.categoryId();
            this.courseId = q.courseId();
            this.week = q.week();
            this.weekday = q.weekday();
            this.period = q.period();
            this.firstPeriod = q.firstPeriod();
            this.lastPeriod = q.lastPeriod();
            this.hideFull = Boolean.TRUE.equals(q.hideFull());
            this.hideConflict = Boolean.TRUE.equals(q.hideConflict());
        }

        private static String clean(String value) {
            return value == null || value.isBlank() ? null : value.strip();
        }
    }

    record MeetingRow(
            long sectionId,
            long meetingId,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            Integer[] weeks,
            String room,
            Long changeId) {}

    record AlertRow(
            long sectionId,
            ScheduleKind kind,
            long referenceId,
            String name,
            String classCode,
            EnrollmentSource source,
            String campus,
            int weekday,
            int firstPeriod,
            int lastPeriod,
            Integer[] weeks) {}

    record PriorStudyRow(
            long courseId,
            long termId,
            String termName,
            boolean passed,
            Recognition recognition) {}

    default EnrollmentSource findActiveSource(long studentId, long sectionId) {
        var row =
                selectOne(
                        Wrappers.<EnrollmentEntity>lambdaQuery()
                                .select(EnrollmentEntity::getSource)
                                .eq(EnrollmentEntity::getStudentId, studentId)
                                .eq(EnrollmentEntity::getSectionId, sectionId)
                                .eq(EnrollmentEntity::getActive, true));
        return row == null ? null : row.source;
    }

    default void dropActive(long studentId, long sectionId) {
        update(
                null,
                Wrappers.<EnrollmentEntity>lambdaUpdate()
                        .eq(EnrollmentEntity::getStudentId, studentId)
                        .eq(EnrollmentEntity::getSectionId, sectionId)
                        .eq(EnrollmentEntity::getActive, true)
                        .set(EnrollmentEntity::getActive, false)
                        .set(EnrollmentEntity::getUpdatedAt, OffsetDateTime.now()));
    }

    default IPage<Section> search(long student, Search q) {
        return searchSections(
                Page.of(q.pageNumber(), q.pageSize()), student, new SearchFilter(q));
    }

    IPage<Section> searchSections(
            IPage<Section> page, @Param("student") long student, @Param("q") SearchFilter q);

    List<Section> official(@Param("student") long student, @Param("term") long term);

    Section visible(@Param("student") long student, @Param("section") long section);

    @Select("SELECT major,entry_year FROM app_user WHERE id=#{student}")
    Student profile(long student);

    @Select(
            """
            SELECT s.id,s.course_id,c.name,s.class_code,s.time_kind FROM enrollment e
            JOIN section s ON s.id=e.section_id JOIN course c ON c.id=s.course_id
            WHERE e.student_id=#{student} AND e.active AND s.term_id=#{term}
            """)
    List<Reference> references(@Param("student") long student, @Param("term") long term);

    @Select(
            """
            SELECT category_id AS id,category_name AS name FROM student_program_gap
            WHERE student_id=#{student} AND term_id=#{term} ORDER BY category_name,category_id
            """)
    List<Category> gaps(@Param("student") long student, @Param("term") long term);

    List<MeetingRow> meetings(@Param("ids") List<Long> ids);

    List<AlertRow> alerts(@Param("student") long student, @Param("ids") List<Long> ids);

    List<PriorStudyRow> priorStudies(
            @Param("student") long student,
            @Param("term") long term,
            @Param("courseIds") List<Long> courseIds);

    @Select(
            """
            SELECT DISTINCT s.campus FROM section s
            WHERE s.term_id=#{term} AND s.status IN ('PUBLISHED','CLOSED')
            ORDER BY s.campus
            """)
    List<String> campuses(long term);

    @Select(
            """
            SELECT DISTINCT c.department FROM section s JOIN course c ON c.id=s.course_id
            WHERE s.term_id=#{term} AND s.status IN ('PUBLISHED','CLOSED')
            ORDER BY c.department
            """)
    List<String> departments(long term);

    @Select(
            """
            SELECT DISTINCT c.category FROM section s JOIN course c ON c.id=s.course_id
            WHERE s.term_id=#{term} AND s.status IN ('PUBLISHED','CLOSED')
            ORDER BY c.category
            """)
    List<String> categories(long term);

    @Insert(
            """
            INSERT INTO enrollment(student_id,section_id,source) VALUES(#{student},#{section},'SELF')
            ON CONFLICT(student_id,section_id) DO UPDATE SET active=true,source='SELF',updated_at=now()
            """)
    void enroll(@Param("student") long student, @Param("section") long section);

    @Select(
            value =
                    "UPDATE enrollment SET active=false,updated_at=now() WHERE section_id=#{section} AND"
                        + " active RETURNING student_id",
            affectData = true)
    List<Long> withdraw(long section);

    @Select(
            """
            SELECT a.id,a.action,c.name,c.code,s.class_code,a.detail,a.occurred_at FROM activity a
            JOIN section s ON s.id=a.section_id JOIN course c ON c.id=s.course_id
            WHERE a.subject_id=#{student} AND s.term_id=#{term}
              AND a.action IN ('ENROLL','DROP','ADMIN_CANCEL_SECTION_DROP')
            ORDER BY a.occurred_at DESC,a.id DESC
            """)
    List<Event> history(@Param("student") long student, @Param("term") long term);
}
