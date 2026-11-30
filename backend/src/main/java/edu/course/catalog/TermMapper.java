package edu.course.catalog;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
interface TermMapper extends BaseMapper<Term> {
    @Select(
            """
            SELECT coalesce(max(w.week),0) FROM meeting m JOIN section s ON s.id=m.section_id
            CROSS JOIN LATERAL unnest(m.weeks) w(week) WHERE s.term_id=#{term}
            """)
    int lastScheduledWeek(long term);
}
