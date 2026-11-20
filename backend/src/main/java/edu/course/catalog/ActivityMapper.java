package edu.course.catalog;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ActivityMapper extends BaseMapper<ActivityRecord> {

    @Select("""
            <script>
            SELECT a.id, a.actor_id, actor.display_name AS actor_name, actor.role AS actor_role,
                   a.action, a.section_id,
                   CASE WHEN s.id IS NOT NULL THEN CONCAT(c.code, ' ', c.name, ' (', s.class_code, '班)') ELSE NULL END AS section_label,
                   a.subject_id, subj.display_name AS subject_name,
                   a.detail, a.occurred_at
            FROM activity a
            JOIN app_user actor ON actor.id = a.actor_id
            LEFT JOIN section s ON s.id = a.section_id
            LEFT JOIN course c ON c.id = s.course_id
            LEFT JOIN app_user subj ON subj.id = a.subject_id
            <where>
                <if test="sectionId != null">
                    AND a.section_id = #{sectionId}
                </if>
            </where>
            ORDER BY a.occurred_at DESC, a.id DESC
            LIMIT #{limit}
            </script>
            """)
    List<ActivityRow> selectRecent(@Param("sectionId") Long sectionId, @Param("limit") int limit);

    class ActivityRow {
        public long id;
        public long actorId;
        public String actorName;
        public String actorRole;
        public String action;
        public Long sectionId;
        public String sectionLabel;
        public Long subjectId;
        public String subjectName;
        public String detail;
        public Instant occurredAt;
    }
}
