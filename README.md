# 学业规划与选课决策辅助系统

学生在正式课表上预览候选教学班、办理试选与补退并核对培养进度；系统管理员通过管理端（平台运维与数据治理后台）查看平台概览、管理账号、只读核查校方课程与开课库、批量同步与维护近 4 年本科培养方案库，并检索操作日志。

## 本地演示

在仓库根目录启动：

```sh
docker compose up -d --build --wait
```

首次创建数据库时会载入脱敏后的真实课程数据基线：4 个培养方案版本（2024/2025 级软件工程、2024 级历史学与历史学强基计划）、494 门课程、3 个学期、319 个教学班、共享课程包、动态匹配规则及确认快照。数据来源和重新生成方式见[种子数据说明](deploy/postgres/seed/README.md)。

| 入口 | 演示账号 | 示例任务 |
| --- | --- | --- |
| [学生端](http://localhost:8170/student/) | `student`、`student2`、`student3`、`student4` | 比较两门同名“人机交互系统”；`student` 查看 57 门已通过课程和本学期在修的指选课；`student2` 查看 2025 级学科基础 A/B 二选一与保研建议；`student3` 查看《中国通史（四）》同时命中专业核心与思政课程包；`student4` 查看强基第二外语四选一和本学期/历史开课提示。 |
| [管理端](http://localhost:8170/admin/) | `admin` | 查看平台运行概览、管理学生与管理员账号，只读核查课程与开课库，一键同步近 4 年南大本科主修培养方案并维护结构化规则，检索系统操作日志。 |

演示账号的密码为 `CourseDemo2026!`。运行 `docker compose stop` 可停止服务并保留数据。Web、PostgreSQL 和 Redis 默认分别监听本机 8170、55432 和 56379 端口，无需额外复制配置模板即可直接启动；如需覆盖端口、数据库口令或签名密钥，可在 `.env` 中设置 `WEB_PORT`、`DB_PORT`、`REDIS_PORT`（兼容 `CACHE_PORT`）及 `JWT_PRIVATE_KEY`。

### 真实邮箱验证码（SMTP）配置

默认 `APP_MAIL_MODE=log`（验证码输出到后端日志并在本地演示界面返回开发验证码）。如需启用真实邮箱发信，在根目录 `.env` 中配置 SMTP 参数后重启后端容器（`docker compose up -d backend`）：

```env
APP_MAIL_MODE=smtp
APP_MAIL_SMTP_HOST=smtp.qq.com
APP_MAIL_SMTP_PORT=465
APP_MAIL_SMTP_SSL=true
APP_MAIL_SMTP_USERNAME=你的邮箱@qq.com
APP_MAIL_SMTP_PASSWORD=你的SMTP授权码
APP_MAIL_FROM=你的邮箱@qq.com
```

说明：端口为 `465` 时自动启用 SSL，端口为 `587` 时默认使用 STARTTLS（`APP_MAIL_SMTP_STARTTLS=true`）；启用 `APP_MAIL_MODE=smtp` 后接口将不再返回开发验证码。

## 工程结构

- `backend` 使用 Java 21 和 Spring Boot。身份、开课、教学变更、选退、培养方案、修读成绩、进度与审计按业务模块组织；培养方案支持 `ALL` / `CHOOSE_K` 要求节点、`GRADUATION` / `ADVISORY` 要求级别、共享课程包、动态匹配规则、认定学分覆盖、门数/学分上限以及仅满足条件不额外加分。进度模块按全局去重后的学分贡献核算，并在确认成绩时保存多命中快照。主配置自动导入可选的本机覆盖文件 `backend/src/main/resources/application-local.yml`（可参考同目录 `application-local.example.yml`，实际文件已忽略并在打包及镜像构建时排除）。
- `frontend/apps` 的两个 Vue 应用（`student`、`admin`）按角色独立构建，容器内仅负责静态资源托管与路由回退，`deploy/nginx/` 提供入口反向代理。`frontend/packages/shared` 提供登录、学期上下文、培养进度组件及跨端共用的教学和培养类型。
- `deploy/postgres/schema/` 保存 PostgreSQL 建表与视图函数；`deploy/postgres/seed/seed.sql` 是由 `generate.mjs` 从[调研证据](docs/requirements/research-evidence/2026-12-11/)生成的真实脱敏初始化数据。`deploy/dev/` 提供仅含 PostgreSQL 与 Redis 的本机开发中间件编排，`deploy/test/` 提供独立端口与数据卷的容器化测试/验收编排。Redis 保存各角色的刷新凭证。
- [工作约定](AGENTS.md)说明文档权威来源与工程边界，[需求规格](docs/srs.md)说明业务行为和验收场景，[系统架构](docs/architecture.md)说明模块写入职责、数据关系与并发边界，[培养要求规则、进度核算与真实数据基线设计](docs/curriculum-and-progress-design.md)说明结构化要求模型与核算算法。[OpenAPI 契约](docs/openapi.yaml)来自运行中的后端，也可使用[交互式接口文档](http://localhost:8170/api/swagger-ui/index.html)。

## 数据来源

课程目录、培养方案、开课与成绩快照来自南京大学网上办事服务大厅（`qxfacx` 培养方案、`cjcx` 成绩、`kcbcx` 全校课表）以及本科生院公开通知；只使用本人可见或公开的去标识课程数据，学生姓名、登录名和学工号为演示身份。参考 [CourseCompass](https://github.com/Viyangle/CourseCompass) 验证的只读接口与 Cookie 导入方式获取数据，未绕过验证码，也不写入学校系统。原始快照、采集日期、字段释义与证据索引见[调研证据说明](docs/requirements/research-evidence/README.md)和[种子数据说明](deploy/postgres/seed/README.md)。

## 开发与验证

开发环境使用 Java 21、Maven 和 Node.js 24。可先启动仅含中间件的开发环境：

```sh
docker compose -f deploy/dev/docker-compose.yml up -d --wait
```

若需自定义端口或密码，可在 `deploy/dev/.env` 中覆盖环境变量。在 `backend` 目录执行 `mvn spring-boot:run` 启动 API。在 `frontend` 目录执行 `corepack pnpm install --frozen-lockfile` 和 `corepack pnpm dev` 启动前端开发服务器。前端检查命令为 `corepack pnpm typecheck`、`corepack pnpm lint`、`corepack pnpm format:check`、`corepack pnpm test` 和 `corepack pnpm build`。

后端单元测试直接运行，不启动 Spring 容器或 Docker：

```sh
cd backend
mvn test
```

Spring Boot 集成测试需要 Java 21、Maven、Docker、Bash 和 OpenSSL。在仓库根目录执行：

```sh
./backend/test-integration.sh
```

脚本创建一次性 `postgres:17-alpine` 和 `redis:8-alpine` 容器，绑定随机本机端口，先按序加载 `deploy/postgres/schema/*.sql`，再加载 `deploy/postgres/seed/*.sql`，然后执行 `mvn verify`。测试数据位于临时容器的内存文件系统，脚本退出时删除容器及其匿名卷，不使用 `course-workflows`、`cms-dev` 或 `cms-test` 的数据库或卷。测试连接参数由脚本生成，缺少参数时集成测试直接失败。可用 `./backend/test-integration.sh -Dit.test=SessionIntegrationTests` 单独运行一个集成测试类。

单元测试与集成测试统一使用 Spring Boot 管理的 JUnit 6（Jupiter API）。`mvn test` 由 Surefire 执行 `*Test.java`；`mvn verify` 先运行单元测试，再由 Failsafe 执行 `*IntegrationTests.java`。集成测试保留真实安全过滤链，通过登录取得 JWT，覆盖会话轮换、教学班筛选、并发选退、开课与按周变更、共享课程包与动态规则、多选一路径、学分去重与上限、成绩多命中快照与人工认定。报告分别位于 `backend/target/surefire-reports` 和 `backend/target/failsafe-reports`。

浏览器系统验收使用独立的容器测试环境（默认监听 `8171`、`55433`、`56380` 端口及独立数据卷，与 `course-workflows` 和 `cms-dev` 隔离），会执行学生选退操作：

```sh
docker compose -f deploy/test/docker-compose.yml up -d --build --wait
cd frontend
corepack pnpm install --frozen-lockfile
corepack pnpm exec playwright install chromium --only-shell
PORTAL_URL=http://127.0.0.1:8171 corepack pnpm test:portals
```

浏览器验收使用真实演示账号，覆盖跨页学期选择、提交回执中断后的核对与退课、历史认定学分、手机宽度下的查课及双端会话隔离。也可通过 `PORTAL_URL` 指定根目录编排（`http://127.0.0.1:8170`）或其他 Web 地址。

## 需求与调研

- [初步需求](docs/requirements/initial-requirements.md)列出拟建系统的功能、需求依据和待确认事项。
- [现有系统调研报告](docs/requirements/existing-system-research.md)记录选课流程、现场观察和学生反馈。
- [培养要求与选课决策调研](docs/requirements/curriculum-and-enrollment-research.md)记录跨年级、跨专业培养规则与学生端决策走查。
- [调研证据索引](docs/requirements/research-evidence/README.md)提供截图、操作路径和观察记录。
- [真实数据种子说明](deploy/postgres/seed/README.md)记录数据字段、脱敏边界和重新生成方法。

## 历史归档

[选题说明：学业规划与选课决策辅助系统](docs/archive/选题说明-学业规划与选课决策辅助系统.md)保留了选题阶段的原始构想，供追溯需求来源时参考。
