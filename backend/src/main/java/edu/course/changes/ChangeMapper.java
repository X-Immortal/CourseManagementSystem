package edu.course.changes;

import static edu.course.changes.ChangeModels.*;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
interface ChangeMapper extends BaseMapper<TeachingChangeEntity> {
    @Select(
            """
            SELECT s.id AS section_id,m.meeting_id,c.name AS course_name,s.class_code,u.display_name AS teacher,s.campus,
              m.weekday,m.first_period,m.last_period,m.room,array_agg(m.week ORDER BY m.week) AS weeks,
              (SELECT count(*)::int FROM enrollment e WHERE e.section_id=s.id AND e.active) AS students
            FROM effective_meeting m JOIN section s ON s.id=m.section_id JOIN app_user u ON u.id=s.teacher_id JOIN course c ON c.id=s.course_id
            WHERE s.term_id=#{term} AND s.status IN ('PUBLISHED','CLOSED') AND (#{teacher}::bigint IS NULL OR s.teacher_id=#{teacher})
            GROUP BY s.id,m.meeting_id,c.name,u.display_name,m.weekday,m.first_period,m.last_period,m.room
            ORDER BY c.name,s.class_code,m.weekday,m.first_period
            """)
    List<Lesson> lessons(long term, Long teacher);

    @Select("SELECT section_id FROM meeting WHERE id=#{id}")
    Long sectionForMeeting(long id);

    @Select(
            "SELECT m.section_id FROM teaching_change c JOIN meeting m ON m.id=c.meeting_id WHERE"
                + " c.id=#{id}")
    Long sectionForChange(long id);

    String ITEM_SQL =
            """
            SELECT tc.id,m.id AS meeting_id,s.id AS section_id,c.name AS course_name,s.class_code,u.display_name AS teacher,
              tc.weeks,tc.kind,tc.status,tc.original_weekday,tc.original_first_period,
              tc.original_last_period,tc.original_room,tc.new_weekday,tc.new_first_period,tc.new_last_period,tc.new_room,
              tc.reason,tc.decision_note,tc.proposed_at,
              (SELECT count(*)::int FROM enrollment e WHERE e.section_id=s.id AND e.active) AS students
            FROM teaching_change tc JOIN meeting m ON m.id=tc.meeting_id JOIN section s ON s.id=m.section_id
            JOIN course c ON c.id=s.course_id JOIN app_user u ON u.id=s.teacher_id
            """;

    @Select(
            ITEM_SQL
                    + " WHERE s.term_id=#{term} AND (#{teacher}::bigint IS NULL OR"
                    + " s.teacher_id=#{teacher}) ORDER BY tc.proposed_at DESC,tc.id DESC")
    List<Item> changes(long term, Long teacher);

    @Select(ITEM_SQL + " WHERE tc.id=#{id}")
    Item get(long id);

    @Select(
            """
            SELECT t.id AS term_id,s.id AS section_id,s.teacher_id,s.status,s.campus
            FROM meeting m JOIN section s ON s.id=m.section_id JOIN term t ON t.id=s.term_id
            WHERE m.id=#{id}
            """)
    Context context(long id);

    @Select(
            """
            SELECT weekday,first_period,last_period,room FROM effective_meeting
            WHERE meeting_id=#{id} AND week=ANY(#{weeks}) ORDER BY week
            """)
    List<Slot> periods(long id, Integer[] weeks);

    @Select(
            """
            SELECT c.name || ' ' || s.class_code || ' 班（第' || m.week || '周）'
            FROM effective_meeting m JOIN section s ON s.id=m.section_id JOIN course c ON c.id=s.course_id
            WHERE s.term_id=#{ctx.termId} AND s.status IN ('PUBLISHED','CLOSED') AND m.meeting_id<>#{meeting}
              AND (s.teacher_id=#{ctx.teacherId} OR (s.campus=#{ctx.campus} AND m.room=#{room}))
              AND m.week=ANY(#{weeks}) AND m.weekday=#{day}
              AND m.first_period<=#{last} AND m.last_period>=#{first}
            ORDER BY m.week LIMIT 1
            """)
    String collision(
            Context ctx, long meeting, Integer[] weeks, int day, int first, int last, String room);

    @Select(
            value =
                    """
                    INSERT INTO teaching_change(meeting_id,weeks,kind,new_weekday,new_first_period,new_last_period,new_room,
                      reason,proposed_by,original_weekday,original_first_period,original_last_period,original_room)
                    VALUES(#{r.meetingId},#{weeks},#{r.kind},#{r.weekday},#{r.firstPeriod},
                      #{r.lastPeriod},#{r.room},#{r.reason},#{actor},#{old.weekday},#{old.firstPeriod},#{old.lastPeriod},#{old.room})
                    RETURNING id
                    """,
            affectData = true)
    long insertChange(Request r, Integer[] weeks, long actor, Slot old);

    @Update(
            """
            UPDATE teaching_change SET status=#{status},decided_by=#{actor},decided_at=clock_timestamp(),decision_note=#{note},
              publication_order=CASE WHEN #{status}='PUBLISHED' THEN nextval('teaching_change_publication_seq') END
            WHERE id=#{id} AND status='PENDING'
            """)
    int decide(long id, Status status, long actor, String note);

    @Insert(
            """
            INSERT INTO change_notice(change_id,student_id)
            SELECT #{change},student_id FROM enrollment WHERE section_id=#{section} AND active
            """)
    void notifyStudents(long change, long section);

    @Select(
            """
            SELECT tc.id,s.id AS section_id,m.id AS meeting_id,c.name,tc.kind,tc.weeks,
                   tc.original_weekday,tc.original_first_period,tc.original_last_period,tc.original_room,
                   tc.new_weekday,tc.new_first_period,tc.new_last_period,tc.new_room,tc.reason,tc.decided_at,
                   n.read_at IS NULL AS unread
            FROM change_notice n JOIN teaching_change tc ON tc.id=n.change_id JOIN meeting m ON m.id=tc.meeting_id
            JOIN section s ON s.id=m.section_id JOIN course c ON c.id=s.course_id
            WHERE n.student_id=#{student} AND s.term_id=#{term} ORDER BY tc.publication_order DESC
            """)
    List<Notice> notices(long student, long term);

    @Update(
            """
            UPDATE change_notice SET read_at=coalesce(read_at,clock_timestamp()) WHERE change_id=#{change} AND student_id=#{student}
            """)
    int markRead(long change, long student);
}
