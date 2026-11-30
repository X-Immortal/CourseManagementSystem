CREATE SEQUENCE teaching_change_publication_seq;
ALTER TABLE teaching_change ADD COLUMN publication_order bigint UNIQUE;
WITH history AS (
    SELECT id,row_number() OVER (ORDER BY decided_at,id) AS publication_order
    FROM teaching_change WHERE status='PUBLISHED'
)
UPDATE teaching_change tc SET publication_order=h.publication_order FROM history h WHERE tc.id=h.id;
SELECT setval('teaching_change_publication_seq',coalesce(max(publication_order),0)+1,false) FROM teaching_change;
ALTER TABLE teaching_change ADD CHECK ((status='PUBLISHED') = (publication_order IS NOT NULL));

CREATE OR REPLACE VIEW effective_meeting AS
SELECT m.section_id,m.id AS meeting_id,w.week,coalesce(c.new_weekday,m.weekday) AS weekday,
       coalesce(c.new_first_period,m.first_period) AS first_period,coalesce(c.new_last_period,m.last_period) AS last_period,
       coalesce(c.new_room,m.room) AS room,c.id AS change_id
FROM meeting m CROSS JOIN LATERAL unnest(m.weeks) AS w(week)
LEFT JOIN LATERAL (
    SELECT tc.* FROM teaching_change tc
    WHERE tc.meeting_id=m.id AND tc.status='PUBLISHED' AND w.week=ANY(tc.weeks)
    ORDER BY tc.publication_order DESC LIMIT 1
) c ON true
WHERE c.kind IS DISTINCT FROM 'CANCEL';

ALTER TABLE change_notice_read RENAME TO change_notice;
ALTER TABLE change_notice ALTER COLUMN read_at DROP DEFAULT, ALTER COLUMN read_at DROP NOT NULL;
INSERT INTO change_notice(change_id,student_id)
SELECT c.id,e.student_id FROM teaching_change c JOIN meeting m ON m.id=c.meeting_id
JOIN enrollment e ON e.section_id=m.section_id AND e.active WHERE c.status='PUBLISHED'
ON CONFLICT DO NOTHING;
