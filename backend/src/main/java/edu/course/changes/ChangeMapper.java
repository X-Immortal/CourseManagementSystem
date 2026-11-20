package edu.course.changes;

import java.util.List;
import org.apache.ibatis.annotations.*;
import static edu.course.changes.ChangeModels.*;

@Mapper
interface ChangeMapper {
    @Select("""
        SELECT s.id AS section_id,m.meeting_id,c.name AS course_name,s.class_code,u.display_name AS teacher,s.campus,
          m.weekday,m.first_period,m.last_period,m.room,string_agg(m.week::text,',' ORDER BY m.week) AS weeks,
          (SELECT count(*)::int FROM enrollment e WHERE e.section_id=s.id AND e.active) AS students
        FROM effective_meeting m JOIN section s ON s.id=m.section_id JOIN app_user u ON u.id=s.teacher_id JOIN course c ON c.id=s.course_id
        WHERE s.term_id=#{term} AND s.status IN ('PUBLISHED','CLOSED') AND (#{teacher}::bigint IS NULL OR s.teacher_id=#{teacher})
        GROUP BY s.id,m.meeting_id,c.name,u.display_name,m.weekday,m.first_period,m.last_period,m.room
        ORDER BY c.name,s.class_code,m.weekday,m.first_period
        """)
    List<Lesson> lessons(long term,Long teacher);

    String ITEM_SQL="""
        SELECT tc.id,m.id AS meeting_id,s.id AS section_id,c.name AS course_name,s.class_code,u.display_name AS teacher,
          array_to_string(tc.weeks,',') AS weeks,tc.kind,tc.status,tc.original_weekday,tc.original_first_period,
          tc.original_last_period,tc.original_room,tc.new_weekday,tc.new_first_period,tc.new_last_period,tc.new_room,
          tc.reason,tc.decision_note,tc.proposed_at,
          (SELECT count(*)::int FROM enrollment e WHERE e.section_id=s.id AND e.active) AS students
        FROM teaching_change tc JOIN meeting m ON m.id=tc.meeting_id JOIN section s ON s.id=m.section_id
        JOIN course c ON c.id=s.course_id JOIN app_user u ON u.id=s.teacher_id
        """;
    @Select(ITEM_SQL+" WHERE s.term_id=#{term} AND (#{teacher}::bigint IS NULL OR s.teacher_id=#{teacher}) ORDER BY tc.proposed_at DESC,tc.id DESC")
    List<Item> changes(long term,Long teacher);
    @Select(ITEM_SQL+" WHERE tc.id=#{id}")
    Item get(long id);

    @Select("""
        SELECT t.id AS term_id,s.id AS section_id,s.teacher_id,t.week_count,s.status,s.campus
        FROM meeting m JOIN section s ON s.id=m.section_id JOIN term t ON t.id=s.term_id
        WHERE m.id=#{id} FOR UPDATE OF t
        """)
    Context lockTerm(long id);

    @Select("""
        SELECT week,weekday,first_period,last_period,room FROM effective_meeting
        WHERE meeting_id=#{id} AND week=ANY(string_to_array(#{weeks},',')::int[]) ORDER BY week
        """)
    List<Occurrence> periods(long id,String weeks);

    @Select("""
        SELECT c.name || ' ' || s.class_code || ' 班（第' || m.week || '周）'
        FROM effective_meeting m JOIN section s ON s.id=m.section_id JOIN course c ON c.id=s.course_id
        WHERE s.term_id=#{ctx.termId} AND s.status IN ('PUBLISHED','CLOSED') AND m.meeting_id<>#{meeting}
          AND (s.teacher_id=#{ctx.teacherId} OR (s.campus=#{ctx.campus} AND m.room=#{room}))
          AND m.week=ANY(string_to_array(#{weeks},',')::int[]) AND m.weekday=#{day}
          AND m.first_period<=#{last} AND m.last_period>=#{first}
        ORDER BY m.week LIMIT 1
        """)
    String collision(Context ctx,long meeting,String weeks,int day,int first,int last,String room);

    @Select(value="""
        INSERT INTO teaching_change(meeting_id,weeks,kind,new_weekday,new_first_period,new_last_period,new_room,
          reason,proposed_by,original_weekday,original_first_period,original_last_period,original_room)
        VALUES(#{r.meetingId},string_to_array(#{weeks},',')::int[],#{r.kind},#{r.weekday},#{r.firstPeriod},
          #{r.lastPeriod},#{r.room},#{r.reason},#{actor},#{old.weekday},#{old.firstPeriod},#{old.lastPeriod},#{old.room})
        RETURNING id
        """,affectData=true)
    long insert(Request r,String weeks,long actor,Occurrence old);

    @Update("""
        UPDATE teaching_change SET status=#{status},decided_by=#{actor},decided_at=now(),decision_note=#{note}
        WHERE id=#{id} AND status='PENDING'
        """)
    int decide(long id,Status status,long actor,String note);
    @Insert("INSERT INTO activity(actor_id,section_id,action,detail) VALUES(#{actor},#{section},#{action},#{detail})")
    void log(long actor,long section,String action,String detail);
}
