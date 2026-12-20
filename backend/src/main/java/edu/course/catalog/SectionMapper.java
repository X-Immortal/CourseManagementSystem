package edu.course.catalog;

import static edu.course.catalog.CatalogModels.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import edu.course.academic.SectionStatus;

import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
interface SectionMapper extends BaseMapper<SectionEntity> {
    String SECTION =
            """
            SELECT s.id,c.id AS course_id,c.code,c.name,c.credits,c.department,c.category,c.description,
                   t.id AS term_id,t.name AS term_name,s.teacher_id,u.display_name AS teacher,s.class_code,s.campus,
                   s.capacity,coalesce(ec.enrolled,0)::int AS enrolled,
                   s.required_major,s.required_year,s.add_deadline,s.drop_deadline,s.time_kind,s.status,
                   s.syllabus,s.assessment,s.calendar,s.content_updated_at
            FROM section s
            JOIN course c ON c.id=s.course_id
            JOIN term t ON t.id=s.term_id
            JOIN app_user u ON u.id=s.teacher_id
            LEFT JOIN (SELECT section_id, count(*)::int AS enrolled FROM enrollment WHERE active GROUP BY section_id) ec
                   ON ec.section_id=s.id
            """;

    @Select(
            SECTION
                    + " WHERE s.term_id=#{term} AND (#{teacher}::bigint IS NULL OR"
                    + " s.teacher_id=#{teacher}) ORDER BY c.code,s.class_code")
    List<Section> list(long term, Long teacher);

    @Select(SECTION + " WHERE s.id=#{id}")
    Section get(long id);

    @Select(
            "SELECT id,display_name AS name FROM app_user WHERE role='TEACHER' ORDER BY"
                + " display_name,id")
    List<Teacher> teachers();

    @Select("SELECT EXISTS(SELECT 1 FROM app_user WHERE id=#{id} AND role='TEACHER')")
    boolean isTeacher(long id);

    @Select(
            "SELECT id,weekday,first_period,last_period,weeks,room FROM meeting WHERE"
                + " section_id=#{id} ORDER BY id")
    List<Meeting> meetings(long id);

    @Select(
            """
            SELECT meeting_id AS id,weekday,first_period,last_period,array_agg(week ORDER BY week) AS weeks,room
            FROM effective_meeting WHERE section_id=#{id} GROUP BY meeting_id,weekday,first_period,last_period,room
            ORDER BY weekday,first_period,meeting_id,min(week)
            """)
    List<Meeting> effective(long id);

    @Select(
            """
            SELECT c.name,other.class_code,own.week,own.weekday,greatest(own.first_period,busy.first_period),
                   least(own.last_period,busy.last_period),busy.room,other.teacher_id=s.teacher_id AS teacher_conflict,
                   (other.campus=s.campus AND busy.room=own.room) AS room_conflict
            FROM effective_meeting own JOIN section s ON s.id=own.section_id
            JOIN section other ON other.term_id=s.term_id AND other.status IN ('PUBLISHED','CLOSED') AND other.id<>s.id
            JOIN effective_meeting busy ON busy.section_id=other.id AND busy.week=own.week AND busy.weekday=own.weekday
                AND busy.first_period<=own.last_period AND busy.last_period>=own.first_period
            JOIN course c ON c.id=other.course_id
            WHERE s.id=#{id} AND (other.teacher_id=s.teacher_id OR (other.campus=s.campus AND busy.room=own.room))
            ORDER BY own.week,own.weekday,own.first_period,other.id
            """)
    List<Conflict> conflicts(long id);

    @Select(
            value =
                    """
                    INSERT INTO section(course_id,term_id,teacher_id,class_code,campus,time_kind,capacity,required_major,
                        required_year,add_deadline,drop_deadline)
                    VALUES(#{courseId},#{termId},#{teacherId},trim(#{classCode}),trim(#{campus}),#{timeKind},#{rules.capacity},
                        nullif(trim(#{rules.requiredMajor}),''),#{rules.requiredYear},#{rules.addDeadline},#{rules.dropDeadline})
                    RETURNING id
                    """,
            affectData = true)
    long insertSection(SectionForm form);

    @Update(
            """
            UPDATE section SET course_id=#{r.courseId},teacher_id=#{r.teacherId},class_code=trim(#{r.classCode}),
                campus=trim(#{r.campus}),time_kind=#{r.timeKind} WHERE id=#{id} AND status='DRAFT'
            """)
    int updateDraft(long id, SectionForm r);

    @Update(
            """
            UPDATE section SET capacity=#{r.capacity},required_major=nullif(trim(#{r.requiredMajor}),''),
                required_year=#{r.requiredYear},add_deadline=#{r.addDeadline},drop_deadline=#{r.dropDeadline}
            WHERE id=#{id} AND status<>'CANCELLED'
            """)
    int rules(long id, Rules r);

    @Update(
            """
            UPDATE section SET syllabus=trim(#{c.syllabus}),assessment=trim(#{c.assessment}),calendar=trim(#{c.calendar}),
                content_updated_at=clock_timestamp() WHERE id=#{id} AND teacher_id=#{teacher} AND status<>'CANCELLED'
            """)
    int content(long id, long teacher, Content c);

    default int transition(long id, SectionStatus expected, SectionStatus target) {
        return update(
                null,
                Wrappers.<SectionEntity>lambdaUpdate()
                        .eq(SectionEntity::getId, id)
                        .eq(SectionEntity::getStatus, expected)
                        .set(SectionEntity::getStatus, target));
    }

    @Insert(
            """
            INSERT INTO meeting(section_id,weekday,first_period,last_period,weeks,room)
            VALUES(#{id},#{m.weekday},#{m.firstPeriod},#{m.lastPeriod},#{weeks},trim(#{m.room}))
            """)
    void insertMeeting(long id, MeetingForm m, Integer[] weeks);

    @Select(
            """
            SELECT u.id,u.username,u.display_name AS name,u.major,u.entry_year,e.source
            FROM enrollment e JOIN app_user u ON u.id=e.student_id WHERE e.section_id=#{id} AND e.active
            ORDER BY u.username
            """)
    List<Student> roster(long id);
}
