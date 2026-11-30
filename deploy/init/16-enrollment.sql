CREATE INDEX meeting_section ON meeting(section_id);
CREATE INDEX published_meeting_change ON teaching_change(meeting_id,publication_order DESC) WHERE status='PUBLISHED';
CREATE INDEX teaching_section_term ON section(term_id,course_id,id) WHERE status IN ('PUBLISHED','CLOSED');

-- 同一份逐周比较供检索筛选、预览与正式提交使用。
CREATE FUNCTION student_schedule_alerts(p_student bigint, p_section bigint)
RETURNS TABLE(kind text, reference_id bigint, course_name text, class_code text, source text,
              campus text, weekday int, first_period int, last_period int, weeks int[])
LANGUAGE sql STABLE AS $$
    SELECT x.kind, x.reference_id, x.name, x.class_code, x.source, x.campus, x.weekday,
           x.first_period, x.last_period, array_agg(DISTINCT x.week ORDER BY x.week)
    FROM (
        SELECT CASE WHEN a.first_period <= b.last_period AND b.first_period <= a.last_period
                    THEN 'CONFLICT' ELSE 'CAMPUS_TRANSFER' END AS kind,
               s.id AS reference_id, c.name, s.class_code, e.source, s.campus, a.weekday, a.week,
               least(greatest(a.first_period,b.first_period),least(a.last_period,b.last_period)) AS first_period,
               greatest(greatest(a.first_period,b.first_period),least(a.last_period,b.last_period)) AS last_period
        FROM section target
        JOIN effective_meeting a ON a.section_id=target.id
        JOIN enrollment e ON e.student_id=p_student AND e.active AND e.section_id<>target.id
        JOIN section s ON s.id=e.section_id AND s.term_id=target.term_id
        JOIN course c ON c.id=s.course_id
        JOIN effective_meeting b ON b.section_id=s.id AND b.week=a.week AND b.weekday=a.weekday
        WHERE target.id=p_section AND (
            (a.first_period <= b.last_period AND b.first_period <= a.last_period)
            OR (target.campus<>s.campus AND (a.first_period=b.last_period+1 OR b.first_period=a.last_period+1))
        )
    ) x
    GROUP BY x.kind,x.reference_id,x.name,x.class_code,x.source,x.campus,x.weekday,x.first_period,x.last_period
    ORDER BY x.kind,x.reference_id,x.weekday,x.first_period,x.last_period
$$;
