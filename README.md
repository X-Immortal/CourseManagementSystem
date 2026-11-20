# 课程与选课管理系统

《人机交互系统》课程项目。学生可以查课、将候选教学班叠加到课表、正式选退并核对培养进度。任课教师维护教学内容和成绩，教务管理员发布开课、处理教学变更并确认认定学分。

## 本地演示

在仓库根目录运行以下命令。首次启动会构建三个 Vue 应用和 Java 后端，并向 PostgreSQL 写入两个学期的虚构样例。

```sh
docker compose up -d --build
```

| 入口 | 演示账号 | 可以演示的任务 |
| --- | --- | --- |
| [学生端](http://localhost:8170/student/) | `student` | 搜索两门同名的“人机交互系统”，预览课表，正式选退，查看培养进度 |
| [教师端](http://localhost:8170/teacher/) | `teacher` | 查看本人教学班名单，编辑大纲，提交变更或成绩 |
| [教务管理端](http://localhost:8170/admin/) | `admin` | 预览与发布教学班，维护选课轮次和培养方案，审核教学变更与成绩 |

各入口的“填入样例”可填写账号和密码。演示密码为 `CourseDemo2026!`，另有 `student2`、`teacher2` 可演示名额竞争与任课权限。运行 `docker compose stop` 可停止演示并保留数据。

初始学生已指选鼓楼校区的“人机交互系统”。在选课工作区预览“外国文学名著赏析”可看到第 2—18 周、周二第 3—4 节的冲突。预览“设计田野实践”可查看自由时间提示，再选入并在正式课表中核对。培养进度中的“体育与健康”提供目录 0.75 学分、认定 1 学分及更正历史的完整示例。

在独立的初始演示数据上可运行选课集成验证。脚本通过 HTTP 使用演示账号，覆盖刷新凭证轮换、指选禁退、奇偶周、最后一席并发和退课后名额释放，结束时撤销测试新增的选课。

```sh
python3 scripts/test_enrollment.py --base-url http://localhost:8170/api
```

## 工程结构

- `frontend/apps/{student,teacher,admin}` 分别构建三端，`frontend/packages/shared` 共享登录、会话和页面布局。进入 `frontend` 后可运行 `corepack pnpm install --frozen-lockfile`、`corepack pnpm typecheck`、`corepack pnpm lint`、`corepack pnpm format:check` 和 `corepack pnpm build`。
- `backend` 使用 Java 21 和 Maven，按身份、开课、正式选退、教学变更和修读进度组织代码。[交互式接口文档](http://localhost:8170/api/swagger-ui/index.html)由后端提供，仓库保留[导出的 OpenAPI 契约](docs/openapi.yaml)。
- `deploy/init` 包含建表和样例数据。PostgreSQL 和 Redis 使用 Compose 命名卷，初始化脚本在首次创建数据库时运行。

## 系统设计

- [软件需求规格](docs/srs.md)给出三端业务规则、演示范围与验收案例。
- [系统架构](docs/architecture.md)说明部署结构、模块职责与选课事务。

## 需求与调研

- [初步需求](docs/requirements/initial-requirements.md)列出拟建系统的功能、需求依据和待确认事项。
- [现有系统调研报告](docs/requirements/existing-system-research.md)记录选课流程、现场观察和学生反馈。
- [调研证据索引](docs/requirements/research-evidence/README.md)提供截图、操作路径和观察记录。

## 历史归档

[选题说明：学业规划与选课决策辅助系统](docs/archive/选题说明-学业规划与选课决策辅助系统.md)保留了选题阶段的原始构想，供追溯需求来源时参考。
