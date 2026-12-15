CREATE INDEX meeting_section ON meeting(section_id);
CREATE INDEX published_meeting_change ON teaching_change(meeting_id,publication_order DESC) WHERE status='PUBLISHED';
CREATE INDEX teaching_section_term ON section(term_id,course_id,id) WHERE status IN ('PUBLISHED','CLOSED');

-- 同一份逐周比较供检索筛选、预览与正式提交使用。
CREATE FUNCTION student_schedule_alerts(p_student bigint, p_section bigint)
RETURNS TABLE(kind text, reference_id bigint, course_name text, class_code text, source text,
              campus text, weekday int, first_period int, last_period int, weeks int[])
LANGUAGE sql STABLE AS $$
    WITH target AS (
        SELECT s.id, s.term_id, s.campus FROM section s WHERE s.id=p_section
    ),
    -- 先物化本人在修教学班的逐周安排，避免逐候选调用时反复展开全库 effective_meeting。
    enrolled_meetings AS MATERIALIZED (
        SELECT e.source, e.section_id, s.term_id, s.campus, s.class_code,
               c.name AS course_name, em.weekday, em.first_period, em.last_period, em.week
        FROM enrollment e
        JOIN section s ON s.id=e.section_id
        JOIN course c ON c.id=s.course_id
        JOIN effective_meeting em ON em.section_id=e.section_id
        WHERE e.student_id=p_student AND e.active
    ),
    x AS (
        SELECT CASE WHEN a.first_period <= b.last_period AND b.first_period <= a.last_period
                    THEN 'CONFLICT' ELSE 'CAMPUS_TRANSFER' END AS kind,
               b.section_id AS reference_id, b.course_name AS name, b.class_code, b.source,
               b.campus, a.weekday, a.week,
               least(greatest(a.first_period,b.first_period),least(a.last_period,b.last_period)) AS first_period,
               greatest(greatest(a.first_period,b.first_period),least(a.last_period,b.last_period)) AS last_period
        FROM target
        JOIN effective_meeting a ON a.section_id=target.id
        JOIN enrolled_meetings b ON b.term_id=target.term_id AND b.section_id<>target.id
            AND b.week=a.week AND b.weekday=a.weekday
        WHERE (a.first_period <= b.last_period AND b.first_period <= a.last_period)
            OR (target.campus<>b.campus AND (a.first_period=b.last_period+1 OR b.first_period=a.last_period+1))
    )
    SELECT x.kind, x.reference_id, x.name, x.class_code, x.source, x.campus, x.weekday,
           x.first_period, x.last_period, array_agg(DISTINCT x.week ORDER BY x.week)
    FROM x
    GROUP BY x.kind,x.reference_id,x.name,x.class_code,x.source,x.campus,x.weekday,x.first_period,x.last_period
    ORDER BY x.kind,x.reference_id,x.weekday,x.first_period,x.last_period
$$;
