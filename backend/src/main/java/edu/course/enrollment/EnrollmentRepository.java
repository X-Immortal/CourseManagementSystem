package edu.course.enrollment;

import static edu.course.enrollment.EnrollmentRecords.*;

import edu.course.academic.EnrollmentSource;
import edu.course.shared.DomainException;
import edu.course.shared.ErrorCode;

import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
class EnrollmentRepository {
    private final JdbcClient db;

    EnrollmentRepository(JdbcClient db) {
        this.db = db;
    }

    private static final String FIELDS =
            """
            s.id,s.term_id,s.course_id,c.code,c.name,c.credits,c.department,c.category,c.description,
            u.display_name AS teacher,s.class_code,s.campus,s.capacity,seats.occupied,s.required_major,s.required_year,
            t.enrollment_opens AS opens,t.enrollment_closes AS closes,s.add_deadline,s.drop_deadline,
            s.time_kind,s.status,mine.source,s.syllabus,s.assessment,s.calendar,s.content_updated_at
            """;
    private static final String JOINS =
            """
             FROM section s JOIN course c ON c.id=s.course_id JOIN app_user u ON u.id=s.teacher_id
             JOIN term t ON t.id=s.term_id
             LEFT JOIN enrollment mine ON mine.section_id=s.id AND mine.student_id=:student AND mine.active
             CROSS JOIN LATERAL (SELECT count(*)::int AS occupied FROM enrollment e
                                 WHERE e.section_id=s.id AND e.active) seats
            """;
    private static final String VISIBLE = "s.status IN ('PUBLISHED','CLOSED')";

    record Matches(List<Section> sections, long total) {}

    Matches search(long student, Search q) {
        var p = new HashMap<String, Object>();
        p.put("student", student);
        p.put("term", q.termId());
        var where = new StringBuilder(" WHERE " + VISIBLE + " AND s.term_id=:term");
        if (q.keyword() != null && !q.keyword().isBlank()) {
            where.append(
                    " AND (strpos(lower(c.code),lower(:keyword))>0 OR"
                        + " strpos(lower(c.name),lower(:keyword))>0)");
            p.put("keyword", q.keyword().strip());
        }
        contains(where, p, "c.code", "code", q.code());
        contains(where, p, "c.name", "name", q.name());
        contains(where, p, "u.display_name", "teacher", q.teacher());
        contains(where, p, "s.campus", "campus", q.campus());
        contains(where, p, "c.department", "department", q.department());
        contains(where, p, "c.category", "category", q.category());
        if (q.courseId() != null) {
            where.append(" AND c.id=:courseId");
            p.put("courseId", q.courseId());
        }
        if (q.categoryId() != null) {
            where.append(
                    """
                     AND EXISTS (SELECT 1 FROM program_category_courses pc
                         JOIN student_program_gap g ON g.category_id=pc.category_id
                         WHERE pc.course_id=c.id AND pc.category_id=:categoryId AND g.student_id=:student AND g.term_id=:term)
                     AND NOT EXISTS (SELECT 1 FROM recognized_result r JOIN term completed ON completed.id=r.term_id
                         WHERE r.student_id=:student AND r.course_id=c.id AND r.recognition='COUNTED'
                         AND (completed.starts_on,completed.id)<=(t.starts_on,t.id))
                    """);
            p.put("categoryId", q.categoryId());
        }
        if (q.weekday() != null || q.period() != null) {
            where.append(
                    " AND EXISTS (SELECT 1 FROM effective_meeting em WHERE em.section_id=s.id");
            if (q.weekday() != null) {
                where.append(" AND em.weekday=:weekday");
                p.put("weekday", q.weekday());
            }
            if (q.period() != null) {
                where.append(" AND :period BETWEEN em.first_period AND em.last_period");
                p.put("period", q.period());
            }
            where.append(")");
        }
        if (Boolean.TRUE.equals(q.hideFull())) where.append(" AND seats.occupied<s.capacity");
        if (Boolean.TRUE.equals(q.hideConflict()))
            where.append(
                    """
                     AND NOT EXISTS (SELECT 1 FROM student_schedule_alerts(:student,s.id) a WHERE a.kind='CONFLICT')
                    """);
        long total = db.sql("SELECT count(*)" + JOINS + where).params(p).query(Long.class).single();
        p.put("size", q.pageSize());
        p.put("offset", (long) (q.pageNumber() - 1) * q.pageSize());
        var rows =
                db.sql(
                                "SELECT "
                                        + FIELDS
                                        + JOINS
                                        + where
                                        + " ORDER BY c.code,s.class_code,s.id LIMIT :size OFFSET"
                                        + " :offset")
                        .params(p)
                        .query(Section.class)
                        .list();
        return new Matches(rows, total);
    }

    private static void contains(
            StringBuilder where, Map<String, Object> p, String column, String key, String value) {
        if (value == null || value.isBlank()) return;
        where.append(" AND strpos(lower(")
                .append(column)
                .append("),lower(:")
                .append(key)
                .append("))>0");
        p.put(key, value.strip());
    }

    List<Section> official(long student, long term) {
        return db.sql(
                        "SELECT "
                                + FIELDS
                                + JOINS
                                + " WHERE s.term_id=:term AND mine.id IS NOT NULL ORDER BY"
                                + " c.code,s.class_code")
                .param("student", student)
                .param("term", term)
                .query(Section.class)
                .list();
    }

    Section visible(long student, long section) {
        return db.sql("SELECT " + FIELDS + JOINS + " WHERE s.id=:id AND " + VISIBLE)
                .param("student", student)
                .param("id", section)
                .query(Section.class)
                .optional()
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "教学班不存在或未开放查看"));
    }

    Student profile(long student) {
        return db.sql("SELECT major,entry_year FROM app_user WHERE id=?")
                .param(student)
                .query(Student.class)
                .single();
    }

    List<Reference> references(long student, long term) {
        return db.sql(
                        """
                        SELECT s.id,s.course_id,c.name,s.class_code,s.time_kind FROM enrollment e
                        JOIN section s ON s.id=e.section_id JOIN course c ON c.id=s.course_id
                        WHERE e.student_id=? AND e.active AND s.term_id=?
                        """)
                .param(student)
                .param(term)
                .query(Reference.class)
                .list();
    }

    List<Category> gaps(long student, long term) {
        return db.sql(
                        """
                        SELECT category_id AS id,category_name AS name FROM student_program_gap
                        WHERE student_id=? AND term_id=? ORDER BY category_name,category_id
                        """)
                .param(student)
                .param(term)
                .query(Category.class)
                .list();
    }

    private static List<Integer> weeks(ResultSet rs) throws SQLException {
        return List.of((Integer[]) rs.getArray("weeks").getArray());
    }

    private static <T> ResultSetExtractor<Map<Long, List<T>>> bySection(RowMapper<T> mapper) {
        return rows -> {
            var result = new HashMap<Long, List<T>>();
            int index = 0;
            while (rows.next()) {
                var entries =
                        result.computeIfAbsent(
                                rows.getLong("section_id"), ignored -> new ArrayList<>());
                entries.add(mapper.mapRow(rows, index++));
            }
            return result;
        };
    }

    Map<Long, List<Meeting>> meetings(List<Long> ids) {
        return db.sql(
                        """
                        SELECT section_id, meeting_id, weekday, first_period, last_period, room, change_id,
                               array_agg(week ORDER BY week) AS weeks
                        FROM effective_meeting WHERE section_id IN (:ids)
                        GROUP BY section_id, meeting_id, weekday, first_period, last_period, room, change_id
                        ORDER BY weekday, first_period, meeting_id, change_id NULLS FIRST
                        """)
                .param("ids", ids)
                .query(
                        bySection(
                                (row, index) ->
                                        new Meeting(
                                                row.getLong("meeting_id"),
                                                row.getInt("weekday"),
                                                row.getInt("first_period"),
                                                row.getInt("last_period"),
                                                weeks(row),
                                                row.getString("room"),
                                                row.getObject("change_id", Long.class))));
    }

    Map<Long, List<ScheduleAlert>> alerts(long student, List<Long> ids) {
        return db.sql(
                        """
                        SELECT s.id AS section_id, a.*
                        FROM section s CROSS JOIN LATERAL student_schedule_alerts(:student, s.id) a
                        WHERE s.id IN (:ids)
                        """)
                .param("student", student)
                .param("ids", ids)
                .query(
                        bySection(
                                (row, index) ->
                                        new ScheduleAlert(
                                                ScheduleKind.valueOf(row.getString("kind")),
                                                row.getLong("reference_id"),
                                                row.getString("course_name"),
                                                row.getString("class_code"),
                                                EnrollmentSource.valueOf(row.getString("source")),
                                                row.getString("campus"),
                                                row.getInt("weekday"),
                                                row.getInt("first_period"),
                                                row.getInt("last_period"),
                                                weeks(row))));
    }

    Receipt receipt(long student, long section) {
        var source =
                db.sql(
                                "SELECT source FROM enrollment WHERE student_id=? AND section_id=?"
                                    + " AND active")
                        .param(student)
                        .param(section)
                        .query(EnrollmentSource.class)
                        .optional();
        return new Receipt(section, source.isPresent(), source.orElse(null));
    }

    void enroll(long student, long section) {
        db.sql(
                        """
                        INSERT INTO enrollment(student_id,section_id,source) VALUES(?,?,'SELF')
                        ON CONFLICT(student_id,section_id) DO UPDATE SET active=true,source='SELF',updated_at=now()
                        """)
                .param(student)
                .param(section)
                .update();
    }

    void drop(long student, long section) {
        db.sql(
                        "UPDATE enrollment SET active=false,updated_at=now() WHERE student_id=? AND"
                            + " section_id=? AND active")
                .param(student)
                .param(section)
                .update();
    }

    List<Long> withdraw(long section) {
        return db.sql(
                        "UPDATE enrollment SET active=false,updated_at=now() WHERE section_id=? AND"
                            + " active RETURNING student_id")
                .param(section)
                .query(Long.class)
                .list();
    }

    List<Event> history(long student, long term) {
        return db.sql(
                        """
                        SELECT a.id,a.action,c.name,c.code,s.class_code,a.detail,a.occurred_at FROM activity a
                        JOIN section s ON s.id=a.section_id JOIN course c ON c.id=s.course_id
                        WHERE a.subject_id=? AND s.term_id=? AND a.action IN ('ENROLL','DROP','ADMIN_CANCEL_SECTION_DROP')
                        ORDER BY a.occurred_at DESC,a.id DESC
                        """)
                .param(student)
                .param(term)
                .query(Event.class)
                .list();
    }
}
