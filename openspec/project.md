# Project Context

## Purpose

「问题闭环管理」全栈 Web 应用（AI Coding 实战面试交付）：检查人/整改人双角色，问题从登记→整改→验证→关闭的全流程线上闭环。需求基准见 `docs/clarifications.md`（30 条已确认结论，唯一需求真相源）。

## Tech Stack

- 前端：Vue 3 + TypeScript + Vite + Element Plus + Pinia + Vue Router + Axios
- 后端：Java 21 + Spring Boot 4.1（`spring-boot-starter-webmvc`）+ MyBatis-Plus（`mybatis-plus-spring-boot4-starter` ≥3.5.14）+ SQLite（sqlite-jdbc，WAL）
- 鉴权：Sa-Token（`sa-token-spring-boot4-starter` ≥1.45.0，token 放 `Authorization: Bearer`，服务端真注销）+ BCrypt（jbcrypt）
- 交付：单容器 Docker Compose；测试：JUnit 5 集成测试 + Playwright e2e

## Project Conventions

### Code Style

- 工程规范以项目根 `CLAUDE.md` 的 `## Architecture (pinned)` 节为准（由 `openspec/changes/add-issue-closed-loop-app/design.md` §2 锁定，实现首日写入）。
- 要点：分层 `controller → service → mapper` 单向依赖；多表写进 Service 且 `@Transactional(rollbackFor = Exception.class)`；状态/类型列一律 INTEGER 配 int 枚举 `fromCode`；表名单数 snake_case；响应信封 `Result<T>` + `ErrorCode` 分段（10xxx 系统/20xxx 认证权限/30xxx 业务）；时区全局 `Asia/Shanghai`；UI 中文。

### Architecture Patterns

- 单体单容器：后端托管前端构建产物；SPA 深链由后端 forward 到 index.html。
- 状态机集中收口在 `IssueServiceImpl`（前置状态 + 角色归属双校验，非法即抛 `BusinessException`）。
- 鉴权：Sa-Token 三层——`SaInterceptor` 全局登录门（放行 login）→ `@SaCheckRole` 角色门（角色来源 `StpInterfaceImpl` 查库）→ Service 归属/前置状态校验。

### Testing Strategy

- 后端：`@SpringBootTest`(MockMvc) 集成测试覆盖状态机、权限、超期、附件约束。
- e2e：Playwright 主链路（含退回与越权被拒），`npm run e2e` 一键。

### Git Workflow

- 主干开发，按 tasks.md 阶段里程碑提交；交付打 tag。

## Domain Context

- 状态机：待整改(1)→接收→整改中(2)→提交→待验证(3)→通过→已关闭(4)；退回(3→2，意见必填)；原整改人继续，无需重新接收。
- 超期 = 当前日期 > 截止日期 且 状态 ≠ 已关闭（查询实时计算，SQL：`deadline < date('now','localtime') AND status <> 4`）。
- 权限：接收/提交仅被指派整改人；登记/验证/退回/改时限任意检查人；角色不可兼任（单一 role 字段）。
- 日志六类动作：登记/接收/提交整改/验证通过/退回/修改时限，随操作自动记录（人快照+时间+状态从→到+说明+附件）。

## Important Constraints

- SQLite 持久化（无外部 DB 依赖）；docker/docker compose 可在 Win/Linux/macOS 复现。
- 附件 ≤10MB，白名单：图片 + pdf/word/excel/txt，落盘数据卷。
- 交付物：README、一键构建/运行脚本、e2e、AI 对话 session 导出。

## External Dependencies

- 无外部服务依赖（纯自包含）。镜像基座：node:20-alpine / maven:3.9-eclipse-temurin-21 / eclipse-temurin:21-jre。
