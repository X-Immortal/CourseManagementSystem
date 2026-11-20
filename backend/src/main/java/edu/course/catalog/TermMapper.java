package edu.course.catalog;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TermMapper extends BaseMapper<Term> {

    @Select("SELECT * FROM term WHERE id = #{id} FOR UPDATE")
    Term lockById(@Param("id") long id);

    @Select("""
            SELECT t.id, t.name, t.week_count, t.starts_on, t.enrollment_opens, t.enrollment_closes,
                   COUNT(s.id) AS section_count,
                   COUNT(s.id) FILTER (WHERE s.status = 'PUBLISHED') AS published_count
            FROM term t
            LEFT JOIN section s ON s.term_id = t.id
            GROUP BY t.id
            ORDER BY t.starts_on DESC, t.id DESC
            """)
    List<TermRow> selectAdminTerms();

    @Select("""
            SELECT COALESCE(MAX(w.week), 0)
            FROM meeting m
            JOIN section s ON s.id = m.section_id
            CROSS JOIN LATERAL unnest(m.weeks) AS w(week)
            WHERE s.term_id = #{termId} AND s.status <> 'CANCELLED'
            """)
    int selectMaxScheduledWeekInTerm(@Param("termId") long termId);

    class TermRow {
        public long id;
        public String name;
        public int weekCount;
        public LocalDate startsOn;
        public Instant enrollmentOpens;
        public Instant enrollmentCloses;
        public int sectionCount;
        public int publishedCount;
    }
}
