package edu.course.catalog;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
interface TermMapper extends BaseMapper<Term> {
    default List<Term> listOrdered() {
        return selectList(
                Wrappers.<Term>lambdaQuery()
                        .orderByDesc(Term::getStartsOn)
                        .orderByDesc(Term::getId));
    }

    @Select(
            """
            SELECT coalesce(max(w.week),0) FROM meeting m JOIN section s ON s.id=m.section_id
            CROSS JOIN LATERAL unnest(m.weeks) w(week) WHERE s.term_id=#{term}
            """)
    int lastScheduledWeek(long term);
}
