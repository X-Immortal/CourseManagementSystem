package edu.course.catalog;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MeetingMapper extends BaseMapper<Meeting> {

    @Select("SELECT id, section_id, weekday, first_period, last_period, weeks, room FROM meeting WHERE section_id = #{sectionId} ORDER BY weekday ASC, first_period ASC, id ASC")
    @Results(id = "meetingMap", value = {
            @Result(column = "id", property = "id", id = true),
            @Result(column = "section_id", property = "sectionId"),
            @Result(column = "weekday", property = "weekday"),
            @Result(column = "first_period", property = "firstPeriod"),
            @Result(column = "last_period", property = "lastPeriod"),
            @Result(column = "weeks", property = "weeks", typeHandler = IntArrayTypeHandler.class),
            @Result(column = "room", property = "room")
    })
    List<Meeting> selectBySectionId(@Param("sectionId") long sectionId);

    @Select("""
            <script>
            SELECT id, section_id, weekday, first_period, last_period, weeks, room
            FROM meeting
            WHERE section_id IN
            <foreach item="sid" collection="sectionIds" open="(" separator="," close=")">
                #{sid}
            </foreach>
            ORDER BY section_id ASC, weekday ASC, first_period ASC, id ASC
            </script>
            """)
    @Results(value = {
            @Result(column = "id", property = "id", id = true),
            @Result(column = "section_id", property = "sectionId"),
            @Result(column = "weekday", property = "weekday"),
            @Result(column = "first_period", property = "firstPeriod"),
            @Result(column = "last_period", property = "lastPeriod"),
            @Result(column = "weeks", property = "weeks", typeHandler = IntArrayTypeHandler.class),
            @Result(column = "room", property = "room")
    })
    List<Meeting> selectBySectionIds(@Param("sectionIds") List<Long> sectionIds);

    @Insert("""
            INSERT INTO meeting(section_id, weekday, first_period, last_period, weeks, room)
            VALUES (#{sectionId}, #{weekday}, #{firstPeriod}, #{lastPeriod},
                    #{weeks, typeHandler=edu.course.catalog.IntArrayTypeHandler}, #{room})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMeeting(Meeting meeting);

    @Select("SELECT EXISTS(SELECT 1 FROM teaching_change c JOIN meeting m ON m.id=c.meeting_id WHERE m.section_id=#{sectionId})")
    boolean hasChanges(long sectionId);

    @Delete("DELETE FROM meeting WHERE section_id = #{sectionId}")
    int deleteBySectionId(@Param("sectionId") long sectionId);

    @Select("""
            <script>
            SELECT em.section_id, em.meeting_id, em.weekday, em.first_period, em.last_period, em.room,
                   BOOL_OR(em.change_id IS NOT NULL) AS adjusted,
                   ARRAY_AGG(DISTINCT em.week ORDER BY em.week) AS weeks
            FROM effective_meeting em
            WHERE em.section_id IN
            <foreach item="sid" collection="sectionIds" open="(" separator="," close=")">
                #{sid}
            </foreach>
            GROUP BY em.section_id, em.meeting_id, em.weekday, em.first_period, em.last_period, em.room
            ORDER BY em.section_id ASC, em.weekday ASC, em.first_period ASC, em.meeting_id ASC
            </script>
            """)
    @Results(value = {
            @Result(column = "section_id", property = "sectionId"),
            @Result(column = "meeting_id", property = "meetingId"),
            @Result(column = "weekday", property = "weekday"),
            @Result(column = "first_period", property = "firstPeriod"),
            @Result(column = "last_period", property = "lastPeriod"),
            @Result(column = "room", property = "room"),
            @Result(column = "adjusted", property = "adjusted"),
            @Result(column = "weeks", property = "weeks", typeHandler = IntArrayTypeHandler.class)
    })
    List<EffectiveMeetingRow> selectEffectiveBySectionIds(@Param("sectionIds") List<Long> sectionIds);

    @Select("""
            SELECT s.id AS section_id, c.code AS course_code, c.name AS course_name, s.class_code,
                   u.display_name AS teacher_name, s.campus, em.room,
                   em.weekday, em.first_period, em.last_period,
                   ARRAY_AGG(DISTINCT em.week ORDER BY em.week) AS weeks
            FROM effective_meeting em
            JOIN section s ON s.id = em.section_id
            JOIN course c ON c.id = s.course_id
            JOIN app_user u ON u.id = s.teacher_id
            WHERE s.term_id = #{termId}
              AND s.status = 'PUBLISHED'
              AND s.id <> #{excludeSectionId}
              AND s.teacher_id = #{teacherId}
            GROUP BY s.id, c.code, c.name, s.class_code, u.display_name, s.campus, em.room,
                     em.weekday, em.first_period, em.last_period
            ORDER BY em.weekday ASC, em.first_period ASC
            """)
    @Results(value = {
            @Result(column = "section_id", property = "sectionId"),
            @Result(column = "course_code", property = "courseCode"),
            @Result(column = "course_name", property = "courseName"),
            @Result(column = "class_code", property = "classCode"),
            @Result(column = "teacher_name", property = "teacherName"),
            @Result(column = "campus", property = "campus"),
            @Result(column = "room", property = "room"),
            @Result(column = "weekday", property = "weekday"),
            @Result(column = "first_period", property = "firstPeriod"),
            @Result(column = "last_period", property = "lastPeriod"),
            @Result(column = "weeks", property = "weeks", typeHandler = IntArrayTypeHandler.class)
    })
    List<PeerEffectiveMeetingRow> selectPublishedEffectiveByTeacher(
            @Param("termId") long termId,
            @Param("teacherId") long teacherId,
            @Param("excludeSectionId") long excludeSectionId
    );

    @Select("""
            SELECT s.id AS section_id, c.code AS course_code, c.name AS course_name, s.class_code,
                   u.display_name AS teacher_name, s.campus, em.room,
                   em.weekday, em.first_period, em.last_period,
                   ARRAY_AGG(DISTINCT em.week ORDER BY em.week) AS weeks
            FROM effective_meeting em
            JOIN section s ON s.id = em.section_id
            JOIN course c ON c.id = s.course_id
            JOIN app_user u ON u.id = s.teacher_id
            WHERE s.term_id = #{termId}
              AND s.status = 'PUBLISHED'
              AND s.id <> #{excludeSectionId}
              AND LOWER(TRIM(s.campus)) = LOWER(TRIM(#{campus}))
            GROUP BY s.id, c.code, c.name, s.class_code, u.display_name, s.campus, em.room,
                     em.weekday, em.first_period, em.last_period
            ORDER BY em.weekday ASC, em.first_period ASC
            """)
    @Results(value = {
            @Result(column = "section_id", property = "sectionId"),
            @Result(column = "course_code", property = "courseCode"),
            @Result(column = "course_name", property = "courseName"),
            @Result(column = "class_code", property = "classCode"),
            @Result(column = "teacher_name", property = "teacherName"),
            @Result(column = "campus", property = "campus"),
            @Result(column = "room", property = "room"),
            @Result(column = "weekday", property = "weekday"),
            @Result(column = "first_period", property = "firstPeriod"),
            @Result(column = "last_period", property = "lastPeriod"),
            @Result(column = "weeks", property = "weeks", typeHandler = IntArrayTypeHandler.class)
    })
    List<PeerEffectiveMeetingRow> selectPublishedEffectiveByCampus(
            @Param("termId") long termId,
            @Param("campus") String campus,
            @Param("excludeSectionId") long excludeSectionId
    );

    class EffectiveMeetingRow {
        public long sectionId;
        public long meetingId;
        public int weekday;
        public int firstPeriod;
        public int lastPeriod;
        public String room;
        public boolean adjusted;
        public List<Integer> weeks;
    }

    class PeerEffectiveMeetingRow {
        public long sectionId;
        public String courseCode;
        public String courseName;
        public String classCode;
        public String teacherName;
        public String campus;
        public String room;
        public int weekday;
        public int firstPeriod;
        public int lastPeriod;
        public List<Integer> weeks;
    }
}
