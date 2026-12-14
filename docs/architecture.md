# 课程系统架构设计

版本 3.0，2026-12-11。

## 运行结构

三个 Vue 3、TypeScript 应用通过独立路径提供学生、教师、教务界面。前端静态 Nginx 容器仅托管编译产物与前端路由回退，入口 Nginx 容器统一转发静态资源与同源 `/api` 请求。Spring Boot 模块化单体以 PostgreSQL 事务完成业务写入。Redis 存储各角色路径的轮换刷新凭证；短期访问令牌只在前端内存中保存。后端使用 Java 21、Spring Security 和 MyBatis-Plus。前端使用 Vue Router、Element Plus 与 pnpm workspace。

```mermaid
flowchart LR
  Portal[三端工作区] --> Gateway[入口 Nginx]
  Gateway --> Web[前端静态容器]
  Gateway --> App[Spring Boot]
  App --> DB[(PostgreSQL)]
  App --> Sessions[(Redis)]
```

## 模块所有权

| 模块 | 写入所有权与协作 |
| --- | --- |
| 身份 | 认证、角色与会话。HTTP 入口将已验证的身份转成业务操作人。 |
| 课程与开课 | 学期与轮次、课程、教学班、基础课时、教学内容。状态迁移校验前置状态；教学内容和开课设置各自限列写入。停开在同一事务内调用选退模块撤销名单。提供跨学期开课可用性查询供进度与缺口引导使用。 |
| 教学变更 | 申请、审批、变更前后安排与通知。发布时按当时有效安排复核；仍授课的已发布和已结选班共同参与教师与教室占用校验。 |
| 正式选退 | 选课关系、来源、人数与本人操作记录。按单个候选班校验，同一套规则供列表和正式提交调用。名额由有效名单计算；培养缺口筛选与候选班培养归属展示调用进度与培养模块的只读能力。 |
| 培养与修读 | 方案版本、学生绑定、结构化要求节点（`ALL` / `CHOOSE_K`、`GRADUATION` / `ADVISORY`）、多路径课程池、共享课程包与动态匹配规则归培养方案维护；一次修读的录入、提交、确认、确认快照、个案人工认定与更正归成绩维护；进度模块统一执行递归达标核算、全局总学分去重、在修必选课分流与可行动缺口聚合。 |
| 审计 | 接收类型化业务动作、操作者、受影响学生与教学班，在调用方事务内追加记录。工作区聚合只读数据。 |

```mermaid
flowchart LR
  Offering[开课] --> Enrollment[选退]
  Offering --> Audit[审计]
  Enrollment --> Audit
  Enrollment --> Overview[进度查询]
  Change[变更] --> Audit
  Results[成绩] --> Program[培养方案]
  Results --> Audit
  Overview --> Results
  Overview --> Program
  Overview --> Offering
```

## 一致性与历史

学期内变更轮次、开课与发布排课时取得学期排他锁；选课以学期共享锁保护规则版本，再按学生、目标班顺序锁定并重新检查。教务操作在锁内读取当前状态或带原状态条件更新。教师教学内容只更新其负责的列。业务变更与审计记录同事务提交。

有效安排由基础课时的周次集合和该片段在对应周最近发布的变更合成。查询、预览和提交使用相同的逐周事实。一次写入只加载目标班及本人的相关数据。规则输出包含稳定原因类型和展示说明，前端依类型呈现。

学生绑定具体培养方案版本。课程可通过显式课程池、共享课程包、属性匹配规则或教务个案人工指定命中一个或多个要求节点。成绩由学生、学期和课程唯一识别，教学班关联与教师名单共用。成绩确认或更正时，除固化课程与成绩事实外，将当时命中的所有要求节点与认定值写入只读快照表，更正保留前后值、原因与操作人。进度核算将“单节点条件满足”与“按修读记录全局去重汇总总学分”分离，使多路径共享课、跨类别重叠课程与仅满足条件不额外加分路径保持数值守恒；详细规则见[培养要求规则、进度核算与真实数据基线设计](curriculum-and-progress-design.md)。

## 数据关系

```mermaid
erDiagram
  TERM ||--o{ SECTION : "开课"
  COURSE ||--o{ SECTION : "开班"
  SECTION ||--o{ MEETING : "基础安排"
  MEETING ||--o{ TEACHING_CHANGE : "调整指定周"
  TEACHING_CHANGE ||--o{ CHANGE_NOTICE : "发布时通知"
  STUDENT ||--o{ ENROLLMENT : "选退"
  SECTION ||--o{ ENROLLMENT : "名单"
  STUDENT ||--o| STUDENT_PROGRAM : "当前绑定"
  PROGRAM_VERSION ||--o{ STUDENT_PROGRAM : "适用版本"
  PROGRAM_VERSION ||--o{ PROGRAM_CATEGORY : "要求节点"
  PROGRAM_CATEGORY ||--o{ PROGRAM_POOL : "显式课程"
  PROGRAM_CATEGORY ||--o{ PROGRAM_MATCH_RULE : "动态匹配规则"
  COURSE ||--o{ PROGRAM_POOL : "参与节点要求"
  COURSE ||--o{ COURSE_GROUP_MEMBER : "归属课程包"
  COURSE_GROUP ||--o{ COURSE_GROUP_MEMBER : "包含课程"
  COURSE_GROUP o|--o{ PROGRAM_MATCH_RULE : "被规则引用"
  STUDENT ||--o{ COURSE_RESULT : "修读"
  TERM ||--o{ COURSE_RESULT : "归档学期"
  COURSE ||--o{ COURSE_RESULT : "归档课程"
  SECTION o|--o{ COURSE_RESULT : "关联班级"
  COURSE_RESULT ||--o{ RESULT_RECOGNITION_SNAPSHOT : "确认认定快照"
```

停开记录、成绩确认和教学变更都需要回溯到业务发生时的事实。停开按当时的正式名单逐人记录；变更按发布时的受影响学生创建通知；成绩保存确认时的课程与多节点命中认定快照。学期课表、候选预览与培养进度则读取当前生效的安排与方案规则。两类读取分别服务于历史核对和当前选课。

## 关键写入

```mermaid
sequenceDiagram
  participant S as 学生
  participant E as 正式选退
  participant P as PostgreSQL
  S->>E: 提交目标教学班
  E->>P: 取得学期共享锁、学生与目标班行锁
  E->>P: 读取轮次、个人资格、名单与相关有效课时
  alt 规则通过
    E->>P: 更新正式选课并追加操作记录
    P-->>E: 提交事务
    E-->>S: 返回正式结果
  else 规则阻塞
    E-->>S: 返回业务原因
  end
  opt 响应中断
    S->>E: 查询本人目标班正式状态
    E-->>S: 返回当前关系和可执行操作
  end
```

名额以有效关系聚合，教学班行锁串行处理同班争抢，学生行锁串行处理本人同时选择不同班导致的同课与时间冲突。学期行的共享锁允许不同学生在不同班同时提交；轮次调整和排课变更以同一行的排他锁保护。各模块共用同一数据库事务，让停开、名单撤销与审计能够一并提交或回滚。

## 真实数据基线与端到端契约

系统初始化加载基于真实采集资料脱敏生成的培养方案、共享课程包、真实课程目录、多学期开课安排与修读记录，并通过结构化 JSON 导入/导出接口支持教务补充或更新方案规则，避免教务端界面过度膨胀。

HTTP 使用资源和领域动作，成功响应为数据或 204，拒绝使用带业务原因的 Problem Detail。控制器和 DTO 是 OpenAPI 的来源。前端共享登录、HTTP、当前学期和导航，各业务切片管理其 API 与页面状态。当前学期与适用方案采用统一解析口径，导航通过路由保留学期。教学周次通过整数集合传输。数据库结构以初始化 SQL 为准。
