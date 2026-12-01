# 课程与选课管理系统

《人机交互系统》课程项目。学生在正式课表上预览候选教学班、办理选退并核对培养进度；教师维护教学内容、申请停调课并提交成绩；教务管理开课、培养方案和成绩认定。

## 本地演示

在仓库根目录启动。首次创建数据库时会载入两个学期的虚构课程、名单及成绩。

```sh
docker compose up -d --build
```

| 入口 | 演示账号 | 示例任务 |
| --- | --- | --- |
| [学生端](http://localhost:8170/student/) | `student`、`student2` | 比较两门同名“人机交互系统”，将“设计田野实践”加入正式课表，核对体育课认定学分。 |
| [教师端](http://localhost:8170/teacher/) | `teacher`、`teacher2` | 查看本人名单，编辑教学内容，申请指定周次的地点变更，按班录入成绩。 |
| [教务端](http://localhost:8170/admin/) | `admin` | 配置补选轮次，预览并发布教学班，审批调课，发布培养方案版本及确认成绩。 |

各端登录页的“填入样例”可填写默认账号。演示账号的密码为 `CourseDemo2026!`。运行 `docker compose stop` 可停止服务并保留数据。Web、PostgreSQL 和 Redis 默认分别监听本机 8170、55432 和 56379 端口，可用 `WEB_PORT`、`DB_PORT` 和 `CACHE_PORT` 调整。

## 工程结构

- `backend` 使用 Java 21 和 Spring Boot。身份、开课、教学变更、选退、培养方案、成绩与进度按业务模块组织。
- `frontend/apps` 的三个 Vue 应用按角色独立构建。`frontend/packages/shared` 提供登录、学期上下文及跨端共用的教学和培养组件。
- `deploy/init` 保存 PostgreSQL 结构和演示样例。Redis 保存各角色的刷新凭证。
- [需求规格](docs/srs.md)说明业务行为和验收场景，[系统架构](docs/architecture.md)说明模块写入职责、数据关系与并发边界。[OpenAPI 契约](docs/openapi.yaml)来自运行中的后端，也可使用[交互式接口文档](http://localhost:8170/api/swagger-ui/index.html)。

## 开发与验证

开发环境使用 Java 21、Maven 和 Node.js 24。先用 `docker compose up -d postgres redis` 启动依赖。在 `backend` 目录执行 `mvn spring-boot:run` 启动 API。在 `frontend` 目录执行 `corepack pnpm install --frozen-lockfile` 和 `corepack pnpm dev` 启动三端开发服务器。前端检查命令为 `corepack pnpm typecheck`、`corepack pnpm lint`、`corepack pnpm format:check` 和 `corepack pnpm build`。

后端单元测试直接运行，不启动 Spring 容器或 Docker：

```sh
cd backend
mvn test
```

Spring Boot 集成测试需要 Java 21、Maven、Docker、Bash 和 OpenSSL。在仓库根目录执行：

```sh
./backend/test-integration.sh
```

脚本创建一次性 `postgres:17-alpine` 和 `redis:8-alpine` 容器，绑定随机本机端口，按顺序加载 `deploy/init/*.sql`，然后执行 `mvn -Pintegration verify`。测试数据位于临时容器的内存文件系统，脚本退出时删除容器及其匿名卷，不使用 `course-workflows` 的数据库或卷。测试连接参数由脚本生成，缺少参数时集成测试直接失败。可用 `./backend/test-integration.sh -Dit.test=SessionIntegrationTests` 单独运行一个集成测试类。

默认 `mvn test` 由 Surefire 使用 JUnit 5 执行 `*Test.java`。`integration` profile 使用与 Spring Boot 4.1.3 一致的 JUnit 6，以满足 Spring 7 测试扩展的版本要求；先运行单元测试，再由 Failsafe 执行 `*IntegrationTests.java`。集成测试保留真实安全过滤链，通过登录取得 JWT，覆盖会话轮换、并发选退、开课与按周变更、培养方案和成绩追溯。每个用例使用独立账号和业务数据。报告分别位于 `backend/target/surefire-reports` 和 `backend/target/failsafe-reports`。

以下全栈系统验收使用独立的初始演示库。开课和培养用例会写入测试课程、成绩和操作记录。按下列顺序执行可先复核初始数据，再验证写入与更正。

```sh
cd frontend
corepack pnpm install --frozen-lockfile
corepack pnpm exec playwright install chromium --only-shell
corepack pnpm test:portals
cd ..
python3 scripts/test_sessions.py --base-url http://localhost:8170/api
python3 scripts/test_enrollment.py --base-url http://localhost:8170/api
python3 scripts/test_offerings.py --base-url http://localhost:8170/api
python3 scripts/test_progress.py --base-url http://localhost:8170/api
```

浏览器验收使用真实演示账号，覆盖跨页学期选择、提交回执中断后的核对与退课、历史认定学分、手机宽度下的查课及三端会话隔离。服务端验收使用 HTTP 接口检查名额争抢、有效安排、通知收件人及成绩审计。浏览器测试可通过 `PORTAL_URL` 指定其他 Web 地址。

## 需求与调研

- [初步需求](docs/requirements/initial-requirements.md)列出拟建系统的功能、需求依据和待确认事项。
- [现有系统调研报告](docs/requirements/existing-system-research.md)记录选课流程、现场观察和学生反馈。
- [调研证据索引](docs/requirements/research-evidence/README.md)提供截图、操作路径和观察记录。

## 历史归档

[选题说明：学业规划与选课决策辅助系统](docs/archive/选题说明-学业规划与选课决策辅助系统.md)保留了选题阶段的原始构想，供追溯需求来源时参考。
