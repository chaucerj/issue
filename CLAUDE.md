<!-- OPENSPEC:START -->
# OpenSpec Instructions

These instructions are for AI assistants working in this project.

Always open `@/openspec/AGENTS.md` when the request:
- Mentions planning or proposals (words like proposal, spec, change, plan)
- Introduces new capabilities, breaking changes, architecture shifts, or big performance/security work
- Sounds ambiguous and you need the authoritative spec before coding

Use `@/openspec/AGENTS.md` to learn:
- How to create and apply change proposals
- Spec format and conventions
- Project structure and guidelines

Keep this managed block so 'openspec update' can refresh the instructions.

<!-- OPENSPEC:END -->

# CLAUDE.md

Behavioral guidelines to reduce common LLM coding mistakes. Merge with project-specific instructions as needed.

**Tradeoff:** These guidelines bias toward caution over speed. For trivial tasks, use judgment.

## 1. Think Before Coding

**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them - don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

## 2. Simplicity First

**Minimum code that solves the problem. Nothing speculative.**

- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes, simplify.

## 3. Surgical Changes

**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it - don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

## 4. Goal-Driven Execution

**Define success criteria. Loop until verified.**

Transform tasks into verifiable goals:
- "Add validation" → "Write tests for invalid inputs, then make them pass"
- "Fix the bug" → "Write a test that reproduces it, then make it pass"
- "Refactor X" → "Ensure tests pass before and after"

For multi-step tasks, state a brief plan:
```
1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
```

Strong success criteria let you loop independently. Weak criteria ("make it work") require constant clarification.
## 5. Parallel Development (Teams Mode)

**When requirements allow parallelization, prefer splitting work into concurrent streams to shorten delivery time.**

- Before coding, assess: can this be decomposed into independent modules with clear interfaces?
- If yes, propose a split plan (e.g. by layer: controller / service / mapper, or by feature module) and confirm with the user.
- Each parallel stream must have:
  - A defined scope (files/modules it owns — no cross-stream edits)
  - Its own success criteria per §4
- Shared contracts (DTOs, enums, Result&lt;T&gt;, schema.sql) are defined FIRST, before streams start.
- Integration conflicts are resolved by the coordinating stream, not by each stream editing the other's code.

**Skip parallel mode when:** the task is trivial, streams would touch the same files, or coordination cost exceeds the time saved.
---

**These guidelines are working if:** fewer unnecessary changes in diffs, fewer rewrites due to overcomplication, and clarifying questions come before implementation rather than after mistakes.

## Architecture (pinned)

- 包根 `com.issueloop`；分层：`controller → service(+impl) → mapper`，依赖只许向下；
  Controller 只做协议适配，不注 Mapper、不写业务分支、不开事务。
- 多表写 / 状态变更一律进 `XxxServiceImpl`，方法必带
  `@Transactional(rollbackFor = Exception.class)`。
- 响应信封 `Result<T>{code,message,data}`；业务异常统一抛 `BusinessException(ErrorCode)`，
  由 `@RestControllerAdvice` 全局处理。错误码分段：10xxx 系统 / 20xxx 认证权限 / 30xxx 业务。
- 命名：Entity 裸名词；DTO 后缀 `DTO`；Mapper `extends BaseMapper`；表名单数 snake_case，
  列 snake_case 驼峰映射；新建 SQL 进 `schema.sql`。
- ★ 状态/类型列一律 INTEGER（status/severity/role/action），实体字段 `Integer`，
  配 `enums` 包 Style-1 int 枚举（`code + desc + fromCode`）互转；JSON 只回 int code。
- 审计列 `create_time` / `modify_time`，TEXT `'yyyy-MM-dd HH:mm:ss'`，由
  `MetaObjectHandler` 统一填充；**禁止用 DB 默认值**（SQLite `CURRENT_TIMESTAMP` 是 UTC）。
- 布尔用 BOOLEAN；本系统无金额字段。时限（deadline）TEXT `'yyyy-MM-dd HH:mm:ss'`（LocalDateTime，精确到秒）。
- 时区全局 `Asia/Shanghai`（JVM `-Duser.timezone` + 容器 `TZ`）。
- 鉴权 Sa-Token（sa-token-spring-boot4-starter ≥1.45.0）：`sa-token.token-name=Authorization`、
  `token-prefix=Bearer`、`timeout=86400`、不读写 Cookie；`SaInterceptor` 拦 `/api/**`
  （放行 `/api/auth/login` 与 `/api/ping` 健康检查）；角色来源 = `StpInterfaceImpl` 查 sys_user.role（实时）；
  `NotLoginException`→HTTP 401（code 20001）、`NotRoleException`→HTTP 403（code 20002），
  均由全局异常处理器映射。
- 密码哈希 jbcrypt（`BCrypt.hashpw/checkpw`，强度 10）；绝不日志打印密码/token。
- 身份在协议层解析（`StpUtil.getLoginIdAsLong()`），Service 接收显式 `operatorId` 参数。
- 时间格式统一 `LocalDateTime`，超期判定（lambda）：`deadline < now AND status <> 4`，
  精确到秒，无 0 点/23:59:59 歧义；TypeHandler 兼容旧按天数据（补 00:00:00）。

## 编码红线（2026-08-18 评审沉淀）

- Controller 只直绑参数（`@ModelAttribute` / `@RequestBody` / `@PathVariable`），
  禁止手工逐字段组装查询对象再转传 Service。
- Service 层禁止魔法值与字符串拼接 SQL：列名、方向、SQL 片段一律命名常量，
  子句用 `Stream` + `Collectors.joining` 拼装；能走绑定参数的值必须参数化。
- 方向/开关类参数（如升降序）不用裸字符串（`"asc"`/`"desc"`）：DTO 与接口
  一律 Boolean 或 Integer（例：`asc=true|false`，缺省降序）；字符串值仅允许
  出现在协议解析边界一次，不得渗入 Service 比较。
- API 出入参统一留痕走 `common/ApiLoggingFilter`：单行记录 方法/URI/入参（截断）/
  HTTP 状态/`Result.code`/耗时；登录与改密请求体不落日志、附件二进制只记状态、
  响应只提取 code/message 不回显原文（防 token 落盘）。
