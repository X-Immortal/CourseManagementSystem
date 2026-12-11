# 课程与选课管理系统

学生在正式课表上预览候选教学班、办理选退并核对培养进度；教师维护教学内容、申请停调课并提交成绩；教务管理开课、培养方案和成绩认定。

## 本地演示

在仓库根目录启动。首次创建数据库时会载入两个学期的虚构课程、名单及成绩。

```sh
docker compose up -d --build --wait
```

| 入口 | 演示账号 | 示例任务 |
| --- | --- | --- |
| [学生端](http://localhost:8170/student/) | `student`、`student2` | 比较两门同名“人机交互系统”，将“设计田野实践”加入正式课表，核对体育课认定学分。 |
| [教师端](http://localhost:8170/teacher/) | `teacher`、`teacher2` | 查看本人名单，编辑教学内容，申请指定周次的地点变更，按班录入成绩。 |
| [教务端](http://localhost:8170/admin/) | `admin` | 配置补选轮次，预览并发布教学班，审批调课，发布培养方案版本及确认成绩。 |

各端登录页的“填入样例”可填写默认账号。演示账号的密码为 `CourseDemo2026!`。运行 `docker compose stop` 可停止服务并保留数据。Web、PostgreSQL 和 Redis 默认分别监听本机 8170、55432 和 56379 端口，无需额外复制配置模板即可直接启动；如需覆盖端口、数据库口令或签名密钥，可在 `.env` 中设置 `WEB_PORT`、`DB_PORT`、`REDIS_PORT`（兼容 `CACHE_PORT`）及 `JWT_PRIVATE_KEY`。

## 工程结构

- `backend` 使用 Java 21 和 Spring Boot。身份、开课、教学变更、选退、培养方案、成绩与进度按业务模块组织；主配置自动导入可选的本机覆盖文件 `backend/src/main/resources/application-local.yml`（可参考同目录 `application-local.example.yml`，实际文件已忽略并在打包及镜像构建时排除）。
- `frontend/apps` 的三个 Vue 应用按角色独立构建，容器内仅负责静态资源托管与路由回退，`deploy/nginx/` 提供入口反向代理。`frontend/packages/shared` 提供登录、学期上下文及跨端共用的教学和培养组件。
- `deploy/postgres/schema/` 和 `deploy/postgres/demo/` 分别保存 PostgreSQL 建表脚本和演示样例数据。`deploy/dev/` 提供仅含 PostgreSQL 与 Redis 的本机开发中间件编排，`deploy/test/` 提供独立端口与数据卷的容器化测试/验收编排。Redis 保存各角色的刷新凭证。
- [工作约定](AGENTS.md)说明文档权威来源与工程边界，[需求规格](docs/srs.md)说明业务行为和验收场景，[系统架构](docs/architecture.md)说明模块写入职责、数据关系与并发边界。[OpenAPI 契约](docs/openapi.yaml)来自运行中的后端，也可使用[交互式接口文档](http://localhost:8170/api/swagger-ui/index.html)。

- [培养要求、已修课程与选课决策调研](docs/requirements/curriculum-and-enrollment-research.md)记录跨年级、跨专业的培养规则与三端走查结果，配套的[调研数据](docs/requirements/research-evidence/2026-12-11/)包含方案目录、教学班和修读样本。

## 开发与验证

开发环境使用 Java 21、Maven 和 Node.js 24。可先启动仅含中间件的开发环境：

```sh
docker compose -f deploy/dev/docker-compose.yml up -d --wait
```

若需自定义端口或密码，可在 `deploy/dev/.env` 中覆盖环境变量。在 `backend` 目录执行 `mvn spring-boot:run` 启动 API。在 `frontend` 目录执行 `corepack pnpm install --frozen-lockfile` 和 `corepack pnpm dev` 启动三端开发服务器。前端检查命令为 `corepack pnpm typecheck`、`corepack pnpm lint`、`corepack pnpm format:check`、`corepack pnpm test` 和 `corepack pnpm build`。

后端单元测试直接运行，不启动 Spring 容器或 Docker：

```sh
cd backend
mvn test
```

Spring Boot 集成测试需要 Java 21、Maven、Docker、Bash 和 OpenSSL。在仓库根目录执行：

```sh
./backend/test-integration.sh
```

脚本创建一次性 `postgres:17-alpine` 和 `redis:8-alpine` 容器，绑定随机本机端口，先按序加载 `deploy/postgres/schema/*.sql`，再按序加载 `deploy/postgres/demo/*.sql`，然后执行 `mvn verify`。测试数据位于临时容器的内存文件系统，脚本退出时删除容器及其匿名卷，不使用 `course-workflows`、`cms-dev` 或 `cms-test` 的数据库或卷。测试连接参数由脚本生成，缺少参数时集成测试直接失败。可用 `./backend/test-integration.sh -Dit.test=SessionIntegrationTests` 单独运行一个集成测试类。

单元测试与集成测试统一使用 Spring Boot 管理的 JUnit 6（Jupiter API）。`mvn test` 由 Surefire 执行 `*Test.java`；`mvn verify` 先运行单元测试，再由 Failsafe 执行 `*IntegrationTests.java`。集成测试保留真实安全过滤链，通过登录取得 JWT，覆盖会话轮换、教学班筛选、并发选退、开课与按周变更、培养缺口和成绩追溯。业务写入用例使用独立账号和数据，初始化样例用例只读核对临时库中的演示培养进度。报告分别位于 `backend/target/surefire-reports` 和 `backend/target/failsafe-reports`。

浏览器系统验收使用独立的容器测试环境（默认监听 `8171`、`55433`、`56380` 端口及独立数据卷，与 `course-workflows` 和 `cms-dev` 隔离），会执行学生选退操作：

```sh
docker compose -f deploy/test/docker-compose.yml up -d --build --wait
cd frontend
corepack pnpm install --frozen-lockfile
corepack pnpm exec playwright install chromium --only-shell
PORTAL_URL=http://127.0.0.1:8171 corepack pnpm test:portals
```

浏览器验收使用真实演示账号，覆盖跨页学期选择、提交回执中断后的核对与退课、历史认定学分、手机宽度下的查课及三端会话隔离。也可通过 `PORTAL_URL` 指定根目录编排（`http://127.0.0.1:8170`）或其他 Web 地址。

## 需求与调研

- [初步需求](docs/requirements/initial-requirements.md)列出拟建系统的功能、需求依据和待确认事项。
- [现有系统调研报告](docs/requirements/existing-system-research.md)记录选课流程、现场观察和学生反馈。
- [调研证据索引](docs/requirements/research-evidence/README.md)提供截图、操作路径和观察记录。

## 历史归档

[选题说明：学业规划与选课决策辅助系统](docs/archive/选题说明-学业规划与选课决策辅助系统.md)保留了选题阶段的原始构想，供追溯需求来源时参考。
