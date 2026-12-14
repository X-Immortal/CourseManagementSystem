# 课程与选课管理系统工作约定

本文件定义本仓库的文档权威来源、架构边界与常用验证入口。

## 文档导航

- [需求规格](docs/srs.md)：三端业务行为、规则边界、真实数据基线与验收场景。
- [系统架构](docs/architecture.md)：运行拓扑、模块写入所有权、并发锁与事务设计。
- [培养要求规则、进度核算与真实数据基线设计](docs/curriculum-and-progress-design.md)：培养要求结构化模型、进度递归核算算法、学生端决策交互、教务端最小维护边界及真实数据迁移规范。
- [OpenAPI 契约](docs/openapi.yaml)：由运行中的后端导出，也可访问本地 Swagger UI（`/api/swagger-ui/index.html`）。
- [项目说明](README.md)：启动方式、端口说明与验证入口。
- [培养要求、已修课程与选课决策调研](docs/requirements/curriculum-and-enrollment-research.md)：跨年级、跨专业培养方案与修读样本取证依据。
- [初步需求与现有系统调研](docs/requirements/initial-requirements.md)：保留原始调研依据与证据索引，供追溯需求来源。

## 架构与模块边界

- **后端**：Java 21、Spring Boot 4.1、Spring Security（JWT + Redis 刷新轮换）、MyBatis-Plus（`BaseMapper` + 自定义 Mapper/XML + `PaginationInnerInterceptor`）、PostgreSQL 17。
- **模块写入职责**：按 `identity`、`catalog`、`changes`、`enrollment`、`program`、`results`、`progress`、`shared`、`workspace` 组织模块；各模块仅写自身所属表，跨模块协作通过公开 Service 与类型化枚举/异常契约完成。
- **前端**：pnpm workspace 管理 `frontend/apps/{student,teacher,admin}` 与共享包 `@cms/shared`（Vue 3 + TypeScript + Vite + Element Plus）。跨应用共享代码通过 `packages/shared/package.json` 的 `exports` 导入，禁止跨包相对路径引用。
- **容器与配置**：
  - `compose.yaml` 提供根目录本地演示环境（`8170`）；`deploy/dev/` 仅起 PostgreSQL 与 Redis 供宿主机热调试；`deploy/test/` 提供独立端口（`8171`）与独立卷的验收编排。
  - 前端 Nginx 容器仅负责静态资源托管与前端路由回退；`/api/` 反向代理统一由入口 `nginx` 容器处理。
  - 数据库脚本分为 `deploy/postgres/schema/`（建表与视图函数）与 `deploy/postgres/seed/`（真实脱敏种子及其生成脚本；`seed.sql` 由 `generate.mjs` 生成）。
  - 主配置 `backend/src/main/resources/application.yml` 自动导入可选的 `application-local.yml`（已忽略并在打包/镜像构建时排除）。

## 验证命令

- **后端单元测试**（无容器依赖）：`cd backend && mvn test`
- **后端集成测试**（自动拉起并销毁一次性 PostgreSQL 17 与 Redis 8 容器）：`./backend/test-integration.sh`
- **前端检查与单元测试**：`cd frontend && corepack pnpm typecheck && corepack pnpm lint && corepack pnpm format:check && corepack pnpm test`
- **三端浏览器验收**（针对独立 `deploy/test` 容器环境）：`PORTAL_URL=http://127.0.0.1:8171 corepack pnpm --dir frontend test:portals`

## Git 协作约定

- 本仓库为团队协作仓库。功能分支合入 `main` 时使用 `git merge --no-ff` 保留合并提交，便于按主干一阶提交（`--first-parent`）追溯阶段里程碑。
- 独立工作分支完成并验证后，提交与推送对应远端分支可直接推进；合入 `main` 需先取得确认，确认合入后可一并同步推送 `origin/main`。重写已推送公共历史（强推、变基共享历史）或删除远端资源前必须确认。
