INSERT INTO program_version(id,code,name,major,entry_year,study_type,min_credits,notes) VALUES
(1,'SE-2024-V1','软件工程本科培养方案','软件工程',2024,'本科',9,'适用于 2024 级软件工程专业本科生。');
INSERT INTO program_category(id,version_id,parent_id,name,min_credits,min_courses,notes) VALUES
(1,1,NULL,'专业教育',5,2,'专业核心与专业选修共同构成本类要求。'),
(2,1,1,'专业核心',3,1,'须完成人机交互系统。'),
(3,1,1,'专业选修',2,1,'可在课程池中选择。'),
(4,1,NULL,'通识教育',2,1,'按实际修得课程认定。'),
(5,1,NULL,'公共必修',1,1,'体育按方案折算学分。');
INSERT INTO program_pool VALUES
(1,2,1,true,3,'按目录学分认定'),(1,3,2,false,2,'按目录学分认定'),
(1,3,5,false,2,'按目录学分认定'),(1,3,7,false,1,'按目录学分认定'),
(1,3,9,false,2,'按目录学分认定'),(1,4,3,false,2,'按目录学分认定'),
(1,4,4,false,2,'按目录学分认定'),(1,5,6,true,1,'体育实践通过后每门认定 1.00 学分');
INSERT INTO student_program VALUES (1,1);
INSERT INTO course_result (
    student_id,term_id,course_id,section_id,status,score,grade_label,passed,
    course_code,course_name,term_name,class_code,catalog_credits,version_id,version_code,
    category_id,category_path,recognized_credits,rule_note,confirmed_by,confirmed_name,confirmed_at)
SELECT 1,s.term_id,s.course_id,CASE WHEN s.term_id=1 THEN s.id END,'CONFIRMED',NULL,'良好',true,c.code,c.name,t.name,CASE WHEN s.term_id=1 THEN s.class_code END,
       c.credits,1,'SE-2024-V1',5,'公共必修',1,p.rule_note,3,'教务演示员',
       CASE s.term_id WHEN 1 THEN '2026-06-26 09:00+08'::timestamptz ELSE '2026-11-20 10:00+08'::timestamptz END
FROM section s JOIN course c ON c.id=s.course_id JOIN term t ON t.id=s.term_id
JOIN program_pool p ON p.course_id=c.id AND p.version_id=1 WHERE s.id IN (7,12);

INSERT INTO course_result(student_id,term_id,course_id,section_id,status,score,passed)
VALUES(1,2,9,10,'SUBMITTED',85,true);

ALTER TABLE program_version ALTER COLUMN id RESTART WITH 2;
ALTER TABLE program_category ALTER COLUMN id RESTART WITH 6;

INSERT INTO result_correction(result_id, before_value, after_value, reason, corrected_by, corrected_name, corrected_at)
SELECT r.id, jsonb_set(to_jsonb(r), '{grade_label}', to_jsonb('合格'::text)), to_jsonb(r),
       '核对体育实践评分记录，等级更正为良好。', 3, '教务演示员', r.confirmed_at + interval '1 day'
FROM course_result r WHERE r.student_id=1 AND r.section_id=7;

INSERT INTO activity(actor_id, action, section_id, subject_id, detail, occurred_at)
SELECT c.corrected_by, 'CORRECT_RESULT', r.section_id, r.student_id, c.reason, c.corrected_at
FROM result_correction c JOIN course_result r ON r.id=c.result_id
WHERE r.student_id=1 AND r.section_id=7;
