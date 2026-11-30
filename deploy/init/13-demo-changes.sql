INSERT INTO teaching_change(meeting_id,weeks,kind,reason,status,proposed_by,decided_by,decided_at,publication_order,
    original_weekday,original_first_period,original_last_period,original_room)
SELECT id,ARRAY[7],'CANCEL','第 7 周安排校外观察，原课堂停课一次。','PUBLISHED',2,3,now(),nextval('teaching_change_publication_seq'),
    weekday,first_period,last_period,room FROM meeting WHERE section_id=10;

INSERT INTO teaching_change(meeting_id,weeks,kind,new_weekday,new_first_period,new_last_period,new_room,
    reason,status,proposed_by,original_weekday,original_first_period,original_last_period,original_room)
SELECT id,ARRAY[11],'ROOM',weekday,first_period,last_period,'南园 302','本次课堂需要分组讨论空间。','PENDING',2,
    weekday,first_period,last_period,room FROM meeting WHERE section_id=10;

INSERT INTO change_notice(change_id,student_id)
SELECT c.id,e.student_id FROM teaching_change c JOIN meeting m ON m.id=c.meeting_id
JOIN enrollment e ON e.section_id=m.section_id AND e.active WHERE c.status='PUBLISHED';
