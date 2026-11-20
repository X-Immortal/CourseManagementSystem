INSERT INTO term(id,name,week_count,starts_on,enrollment_opens,enrollment_closes) VALUES
(1,'2025—2026 春季学期',18,'2026-03-02','2026-02-01','2026-03-20'),
(2,'2026—2027 秋季学期',18,'2026-09-07',now()-interval '10 days',now()+interval '30 days');
INSERT INTO course(id,code,name,credits,department,category,description) VALUES
(1,'25000340','人机交互系统',3,'软件学院','专业核心','从任务观察、原型制作到可用性评估，围绕真实场景设计交互系统。'),
(2,'90213307','人机交互系统',2,'设计学院','专业选修','通过实验工作坊探索界面、物体与人的关系。'),
(3,'00302490','外国文学名著赏析',2,'文学院','通识选修','以经典文学阅读和专题讨论理解作品与时代。'),
(4,'HUM101','美育与审美',2,'艺术学院','通识选修','从声音、图像与空间认识日常审美。'),
(5,'SE210','数据可视化',2,'软件学院','专业选修','使用图形编码和交互技术解释数据。'),
(6,'PE105','体育与健康',0.75,'体育部','公共必修','体能训练及运动实践。'),
(7,'SE220','设计田野实践',1,'软件学院','专业选修','自由时间完成访谈与观察。'),
(8,'DES310','材料与媒介',2,'设计学院','专业选修','材料实验与媒介研究。'),
(9,'SE215','信息设计',2,'软件学院','专业选修','围绕信息结构完成视觉实验。'),
(10,'HUM230','城市文化观察',2,'人文学院','通识选修','从城市现场阅读地方文化。');
INSERT INTO section(id,course_id,term_id,teacher_id,class_code,campus,capacity,time_kind,status,assessment,calendar,syllabus) VALUES
(1,1,2,2,'01','鼓楼',40,'FIXED','PUBLISHED','项目 60% · 期末报告 40%','第 1—4 周 需求调研；第 5—12 周 交互原型；第 13—18 周 评估','以小组项目完成需求研究、设计与验证。'),
(2,2,2,5,'01','仙林',25,'FIXED','PUBLISHED','平时 40% · 项目 60%','',''),
(3,3,2,5,'01','苏州',30,'FIXED','PUBLISHED','论文 60% · 课堂讨论 40%','',''),
(4,4,2,5,'01','鼓楼',1,'FIXED','PUBLISHED','','',''),
(5,5,2,2,'01','鼓楼',1,'FIXED','PUBLISHED','作品集 100%','',''),
(6,5,2,5,'02','仙林',18,'FIXED','PUBLISHED','作品集 100%','',''),
(7,6,1,2,'01','鼓楼',40,'FIXED','CLOSED','实践考核','',''),
(8,7,2,2,'01','鼓楼',20,'FLEXIBLE','PUBLISHED','调研报告 100%','',''),
(9,8,2,5,'01','仙林',20,'UNSCHEDULED','PUBLISHED','','',''),
(10,9,2,2,'01','鼓楼',20,'FIXED','PUBLISHED','课程设计 100%','',''),
(11,10,2,5,'01','鼓楼',18,'FIXED','DRAFT','','',''),
(12,6,2,2,'01','鼓楼',24,'FIXED','PUBLISHED','体能测试与课堂实践','',''),
(13,8,2,5,'02','仙林',12,'FIXED','PUBLISHED','材料研究报告','','');
UPDATE section SET required_major='设计学' WHERE id=13;
UPDATE section SET drop_deadline=now()-interval '1 day' WHERE id=10;
UPDATE section SET content_updated_at=now() WHERE assessment<>'';
INSERT INTO meeting(section_id,weekday,first_period,last_period,weeks,room) VALUES
(1,2,2,4,ARRAY(SELECT generate_series(1,18)),'南园 204'),
(2,2,5,6,ARRAY(SELECT generate_series(1,18)),'设计楼 203'),
(3,2,3,4,ARRAY(SELECT generate_series(2,18)),'文思楼 102'),
(4,5,3,4,ARRAY(SELECT generate_series(1,18)),'艺术楼 301'),
(5,3,3,4,ARRAY(SELECT generate_series(2,18,2)),'南园 405'),
(6,4,1,2,ARRAY(SELECT generate_series(1,16)),'实验楼 402'),
(6,6,7,8,ARRAY[7,11,15],'实验楼 402'),
(7,1,3,4,ARRAY(SELECT generate_series(1,18)),'田径场'),
(10,3,3,4,ARRAY(SELECT generate_series(1,17,2)),'南园 301'),
(11,6,1,2,ARRAY[3,7,11],'文科楼 105'),
(12,5,1,2,ARRAY(SELECT generate_series(1,16)),'田径场'),
(13,1,7,8,ARRAY[2,6,10,14],'设计楼 102');
INSERT INTO enrollment(student_id,section_id,source) VALUES
(1,1,'ASSIGNED'),(1,10,'SELF'),(4,4,'SELF'),(1,7,'SELF');
ALTER TABLE term ALTER COLUMN id RESTART WITH 3;
ALTER TABLE course ALTER COLUMN id RESTART WITH 11;
ALTER TABLE section ALTER COLUMN id RESTART WITH 14;
