# 技术方案 · 问题闭环管理系统

> 需求基准：`docs/clarifications.md`（已确认）+ 原始需求文档。本方案不引入新需求，只做实现设计。
> 本文是技术方案的唯一完整版本（canonical）；`openspec/changes/add-issue-closed-loop-app/design.md` 仅指向此处。
> 状态机（全文沿用）：`待整改(1) →(整改人接收)→ 整改中(2) →(整改人提交)→ 待验证(3) →(检查人通过)→ 已关闭(4)`；`待验证 →(不通过·意见必填)→ 整改中`。
> 修订：2026-08-18 按用户指示——鉴权改 **Sa-Token**（弃 spring-security-crypto / jjwt）、Spring Boot 升 **4.1.x**。

## Context

- 交付物：可在 Win/Linux/macOS 用 docker 一键复现的全栈 demo + e2e 测试，面试评审用。
- 规模假设：单实例、演示级并发（几十用户），数据量 < 1 万条问题。所有"性能/扩展"决策以此为前提，不做超前设计。
- 约束：SQLite 持久化、单容器部署、双角色不可兼任、状态机四态不可增删。

## Goals / Non-Goals

**Goals**
1. 覆盖 `docs/clarifications.md` 全部结论，无遗漏无加戏。
2. `docker compose up --build` 一条命令得到可用系统；`npm run e2e` 一条命令验证主链路。
3. 代码结构清晰可讲：分层单向、状态机集中收口、日志自动留痕。

**Non-Goals**
- 消息通知、统计看板、多租户、国际化、注册功能（文档未要求）。
- 生产级安全加固（HTTPS、防刷限流）——demo 拓扑不需要，风险节记录升级路径。

---

## 1. 技术选型

| 层 | 选型 | 版本基线 | 理由 |
|---|---|---|---|
| 前端框架 | Vue 3 + TypeScript + Vite | 3.4+ / 5.x | 已确认；Vite 开发体验与构建速度 |
| UI 库 | Element Plus | 2.x | `el-table` 自带筛选/排序/分页，正中列表需求；表单/上传/对话框开箱即用 |
| 状态/路由 | Pinia + Vue Router | 4.x / 4.x | 标准配套；auth store 存 token + 用户信息 |
| HTTP | Axios（拦截器带 token、统一错误提示） | 1.x | token 统一放 `Authorization: Bearer` |
| 后端框架 | **Spring Boot** | **4.1.x**（当前补丁版） | 用户指定。注意 SB4 模块化：`spring-boot-starter-web` 已更名 **`spring-boot-starter-webmvc`**，测试切片按官方迁移指南引入 |
| JDK | Java 21（LTS） | Temurin | 已确认；SB4 支持 17+ |
| ORM | MyBatis-Plus | `mybatis-plus-spring-boot4-starter` **3.5.17**（另需 `mybatis-plus-jsqlparser` 同版本——MP 3.5.9+ 把分页插件拆分到该构件） | SB4 必须用专用 starter（旧 starter 自动配置失效）；分页插件 `PaginationInnerInterceptor(DbType.SQLITE)` |
| 驱动 | sqlite-jdbc (xerial) | 3.53.2.1 | JDBC 桥；TEXT 存时间/日期；不自建父目录（已加 `DataDirEnvironmentPostProcessor` 兜底） |
| 连接池 | HikariCP（Boot 默认） | - | 数据源属性加 `journal_mode=WAL`、`busy_timeout=5000`，缓解 SQLite 单写者锁 |
| **鉴权** | **Sa-Token** | `sa-token-spring-boot4-starter` **1.46.0** | 用户指定。登录/注销/角色注解一站式；boot4 专用包自 1.45.0 起提供 |
| 密码哈希 | **jbcrypt**（`org.mindrot:jbcrypt`，仅此一包） | 0.4 | 用户弃用 spring-security-crypto；`BCrypt.hashpw/checkpw` 两行搞定，算法不变 |
| 参数校验 | hibernate-validator（`@Valid` + JSR-303） | 9.x（随 SB4） | 所有写接口 |
| 后端测试 | JUnit 5 + `@SpringBootTest`（MockMvc/MockMvcTester 按 SB4） | - | 状态机/权限/超期集成测试 |
| e2e | Playwright（devDep 放 `web/`，`npm run e2e`） | 1.4x | 已确认最小主链路 |
| 构建/运行 | Docker 多阶段 + compose | - | 单容器（node build → maven build → jre 运行） |

**关键取舍**
- **Sa-Token 替代「jjwt + 手写拦截器」**：登录门/角色门/注销全部由框架承担——`SaInterceptor` + `@SaCheckLogin`/`@SaCheckRole` + `StpUtil.login/logout`，自研面只剩 `StpInterface` 角色加载一个类。额外收益：①退出是**服务端真注销**（原 JWT 方案做不到）；②角色实时查库（用户改角色立即生效，JWT claim 方案要等 token 过期）。
- **会话存储用 Sa-Token 默认内存**：demo 单实例可接受，重启需重新登录；升级路径 = Sa-Token 持久化插件（jdbc/redis），风险节有记录。
- **无 Flyway/Liquibase**：greenfield + 演示库，`schema.sql`（全 `IF NOT EXISTS`，幂等）+ `ApplicationRunner` 空库种子即可。种子为**启动可选项**：`app.seed.enabled`（默认 true，环境变量 `APP_SEED_ENABLED` 可覆写）；开启时也仅在用户表为空时生效，非空库每次启动直接跳过（幂等）。

---

## 2. Architecture（pinned 锁定块）

> 实现首日由任务 1.1 原样写入项目根 `CLAUDE.md` 的 `## Architecture (pinned)` 节，此后以该节为准。

```markdown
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
  （放行 `/api/auth/login`）；角色来源 = `StpInterfaceImpl` 查 sys_user.role（实时）；
  `NotLoginException`→HTTP 401（code 20001）、`NotRoleException`→HTTP 403（code 20002），
  均由全局异常处理器映射。
- 密码哈希 jbcrypt（`BCrypt.hashpw/checkpw`，强度 10）；绝不日志打印密码/token。
- 身份在协议层解析（`StpUtil.getLoginIdAsLong()`），Service 接收显式 `operatorId` 参数。
- 时间格式统一 `LocalDateTime`，超期判定（lambda）：`deadline < now AND status <> 4`，精确到秒；超时窗口 = 截止时间之后、验收关闭之前（待验证也计超时）。不变量：截止时间严格大于创建时间（校验拒绝 `<= now`）；整改完成时间必然大于创建时间（状态机顺序保证）。
```

---

## 3. 数据库表结构

无物理外键（SQLite + 逻辑关联由 Service 保证）；4 张表全部 `CREATE TABLE IF NOT EXISTS`。

```sql
CREATE TABLE IF NOT EXISTS sys_user (
  id          INTEGER PRIMARY KEY AUTOINCREMENT,
  username    TEXT    NOT NULL,
  password    TEXT    NOT NULL,                          -- BCrypt 哈希（jbcrypt）
  real_name   TEXT,                                      -- 显示名，空则回退 username
  role        INTEGER NOT NULL CHECK (role IN (1,2)),    -- 1=检查人 2=整改人（互斥）
  create_time TEXT    NOT NULL,
  modify_time TEXT    NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username ON sys_user(username);

CREATE TABLE IF NOT EXISTS issue (
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  title        TEXT    NOT NULL,
  description  TEXT    NOT NULL,
  severity     INTEGER NOT NULL CHECK (severity IN (1,2,3)),     -- 1一般 2严重 3紧急
  status       INTEGER NOT NULL DEFAULT 1 CHECK (status IN (1,2,3,4)), -- 1待整改 2整改中 3待验证 4已关闭
  inspector_id INTEGER NOT NULL,                         -- 登记人（检查人）
  assignee_id  INTEGER NOT NULL,                         -- 被指派整改人
  deadline     TEXT    NOT NULL,                         -- 'yyyy-MM-dd HH:mm:ss'
  create_time  TEXT    NOT NULL,                         -- 登记时间
  modify_time  TEXT    NOT NULL                          -- ★ 仅状态变更时更新（见下）
);
CREATE INDEX IF NOT EXISTS idx_issue_status      ON issue(status);
CREATE INDEX IF NOT EXISTS idx_issue_assignee    ON issue(assignee_id);
CREATE INDEX IF NOT EXISTS idx_issue_modify_time ON issue(modify_time);

CREATE TABLE IF NOT EXISTS issue_log (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  issue_id      INTEGER NOT NULL,
  operator_id   INTEGER NOT NULL,
  operator_name TEXT    NOT NULL,                        -- 快照（审计不可变，不 join 实时名）
  action        INTEGER NOT NULL CHECK (action IN (1,2,3,4,5,6,7,8)),
  from_status   INTEGER,                                 -- 登记时为 NULL
  to_status     INTEGER,                                 -- 修改时限(6)时为 NULL
  comment       TEXT,                                    -- 退回(5)时应用层必填
  create_time   TEXT    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_issue_log_issue ON issue_log(issue_id);

CREATE TABLE IF NOT EXISTS attachment (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  issue_id      INTEGER NOT NULL,                        -- 冗余，详情页免 join（见要点）
  log_id        INTEGER NOT NULL,                        -- 归属哪次操作
  original_name TEXT    NOT NULL,
  stored_name   TEXT    NOT NULL,                        -- '{uuid}.{ext}'
  file_size     INTEGER NOT NULL,                        -- 字节
  content_type  TEXT,
  uploader_id   INTEGER NOT NULL,
  create_time   TEXT    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_attachment_log   ON attachment(log_id);
CREATE INDEX IF NOT EXISTS idx_attachment_issue ON attachment(issue_id);
```

**设计要点**

| 点 | 决定 | 理由 |
|---|---|---|
| `modify_time` 语义 | **只有状态迁移才写**（登记算首次写入）；修改时限不改它 | 澄清结论 5.3：更新时间 = 状态变化时间。列名与库内统一审计列 `modify_time` 一致，写入时机在设计与本注释中钉死 |
| 列表显示人名 | 查询后在 Service 内存填充（按 inspector_id/assignee_id 批量查 `sys_user`），不冗余存名 | 用户量小、实时正确；改 `real_name` 无需写穿同步；不引入 Mapper XML join |
| 日志存 `operator_name` 快照 | 是 | 审计日志应反映"当时是谁"，语义不可变 |
| `attachment.issue_id` 冗余 | 是（可由 log 推导） | 详情页"基本信息附件 = 登记日志的附件"两次查询即可，免 join；写入在同事务内，不会失配 |
| 用户删除 | 物理删除 + 引用检查（存在关联 issue 即拒绝） | 已有引用守门，软删只会挡 username 复用，无收益 |
| 时间写入 | 全部应用层 `MetaObjectHandler`/Service 显式写，禁 DB 默认值 | SQLite `CURRENT_TIMESTAMP` 是 UTC，与 `Asia/Shanghai` 针脚会错位 |
| 超期可筛选 | SQL 表达式 `deadline < now AND status <> 4`（应用层 `LocalDateTime.now()` 参数化绑定） | TEXT ISO 日期字典序 = 时间序；放 SQL 才能参与分页前的 WHERE；精确到秒 |

**枚举（`enums` 包，Style 1：int code + desc + fromCode，JSON 只回 code，前端映射文案）**

| 枚举 | 取值 |
|---|---|
| `Role` | 1=INSPECTOR 检查人，2=RECTIFIER 整改人（Sa-Token 角色名用字符串 `INSPECTOR`/`RECTIFIER`，由 `StpInterfaceImpl` 从 int 映射） |
| `IssueStatus` | 1=PENDING_RECTIFY 待整改，2=RECTIFYING 整改中，3=PENDING_VERIFY 待验证，4=CLOSED 已关闭 |
| `Severity` | 1=NORMAL 一般，2=SERIOUS 严重，3=URGENT 紧急 |
| `LogAction` | 1=REGISTER 登记，2=ACCEPT 接收，3=SUBMIT 提交整改，4=APPROVE 验证通过，5=REJECT 退回，6=CHANGE_DEADLINE 修改时限（遗留，已并入编辑），7=EDIT 编辑（描述/严重程度/时限），8=CLOSE 关单 |

---

## 4. API 清单

统一前缀 `/api`；信封 `Result<T>`：`{code:0, message:"ok", data:T}`（`code=0` 成功，非 0 见 ErrorCode）。分页 data：`{records, total, current, size}`。

- 认证失败（无/伪/过期 token）→ HTTP 401（`NotLoginException` 映射 20001）；角色不符 → HTTP 403（`NotRoleException` 映射 20002）；业务规则（非法流转、越权操作、删被引用用户、超限附件）→ HTTP 200 + `code=30xxx`（前端按 message 提示）。
- **携带附件的接口**（登记 + 四个动作）用 `multipart/form-data`：文本字段平铺 + `files`（0..N）；纯数据接口 `application/json`。
- 排序防注入：`sortField` 走白名单映射；升降序用布尔参数 `asc`（`true|false`，缺省降序），不用字符串方向值。
- 出入参留痕：`common/ApiLoggingFilter` 统一打点 `/api/**`——单行记录 方法/URI/查询串/JSON 入参（500 字符截断）/HTTP 状态/`Result.code`（非 0 附 message）/耗时；登录与改密请求体不落日志、附件二进制只记状态、响应只提取 code/message 不回显原文（登录响应含 token）。

### 4.1 认证 `AuthController`

| Method | Path | 角色 | 请求 | 响应 data | 说明 |
|---|---|---|---|---|---|
| POST | `/api/auth/login` | 匿名 | `{username,password}` | `{token, user:{id,username,realName,role}}` | BCrypt checkpw 通过后 `StpUtil.login(id)`，token = `StpUtil.getTokenValue()`；错→30xxx |
| GET | `/api/auth/me` | 登录 | - | `user`（同上） | 按 `StpUtil.getLoginIdAsLong()` 查库；前端刷新后恢复会话 |
| POST | `/api/auth/logout` | 登录 | - | - | **服务端真注销**：`StpUtil.logout()` 删会话，原 token 立即失效；前端同时清 localStorage |
| PUT | `/api/auth/password` | 登录 | `{oldPassword,newPassword}` | - | 自助改密，旧密校验；成功后注销该账号全部会话（Sa-Token `StpUtil.logout(loginId)`），前端清 token 回登录页 |
| PUT | `/api/auth/profile` | 登录 | `{realName}` | `UserDTO` | 个人中心自查自改**仅姓名**；username 是登录唯一标识不可改（请求携带 username 字段将被忽略），角色不可自改防提权 |

### 4.2 用户管理 `UserController`（全部 `@SaCheckRole("INSPECTOR")`）

| Method | Path | 请求 | 响应 data | 说明 |
|---|---|---|---|---|
| GET | `/api/users` | `page,size,keyword,role` | 分页 `UserDTO` | keyword 模糊 username/real_name |
| POST | `/api/users` | `{username,password,realName,role}` | `UserDTO` | 角色此时分配；username 唯一 |
| PUT | `/api/users/{id}` | `{realName,role}` | `UserDTO` | username 不可改；改角色实时生效（StpInterface 查库） |
| DELETE | `/api/users/{id}` | - | - | 有关联 issue → 30xxx 拒绝 |
| PUT | `/api/users/{id}/reset-password` | - | - | 重置为 `123456`；被重置账号全部会话立即失效 |
| GET | `/api/users/options` | `role`（可空） | `[{id,realName,username,role}]` | 下拉选项（登记表单/筛选用，不分页）。权限：登录即可（列表筛选对所有角色开放，设计修订自"仅检查人"） |

### 4.3 问题 `IssueController`

| Method | Path | 角色 | 请求 | 响应 data | 说明 |
|---|---|---|---|---|---|
| POST | `/api/issues` | 检查人 | multipart：`title,description,severity,assigneeId,deadline,files` | `IssueDTO` | 校验 assignee 是整改人；status=1；写登记日志；deadline ≥ 今天 |
| GET | `/api/issues` | 登录 | `status,severity,assigneeId,overdue(bool),keyword,page,size,sortField,asc(bool)` | 分页 `IssueListDTO`（含 inspectorName/assigneeName/overdue） | keyword LIKE 主题+描述；默认 `modifyTime desc`，20/页。**数据隔离：整改人服务端强制 `assigneeId=自己`（客户端参数被覆写）** |
| GET | `/api/issues/{id}` | 登录 | - | `IssueDetailDTO` = 基本信息 + logs[]（倒序）；附件字段阶段 4 扩展 | 整改人仅可查看指派给自己的问题（他人问题返回 30009，不泄露存在性） |
| POST | `/api/issues/{id}/accept` | **被指派整改人** | multipart：`comment?,files` | `IssueDTO` | 1→2 |
| POST | `/api/issues/{id}/submit` | **被指派整改人** | multipart：`comment?,files` | `IssueDTO` | 2→3（整改说明与佐证放 comment/files） |
| POST | `/api/issues/{id}/approve` | 任意检查人 | multipart：`comment?,files` | `IssueDTO` | 3→4（验证通过即关闭） |
| POST | `/api/issues/{id}/reject` | 任意检查人 | multipart：`comment(必填),files` | `IssueDTO` | 3→2，comment 空校验 |
| PUT | `/api/issues/{id}` | 任意检查人 | `{description,severity,deadline}` | `IssueDTO` | **编辑问题详情**（详情页入口；主题/整改人不可改；已关闭不可编辑）——改时限属于编辑的一种；不改状态与 modify_time，写 action=7 日志（变更摘要） |
| POST | `/api/issues/{id}/close` | 任意检查人 | `{comment?}` | `IssueDTO` | **直接关单**（任意未关闭状态→已关闭，关单理由选填），写 action=8 日志 |

**动作接口统一规则**：Service 内校验「当前状态 == 期望前置状态」+「操作者角色/归属」（归属由 `StpUtil.getLoginIdAsLong()` 取得后显式传入），违反抛 `BusinessException`（30xxx）；合法时同事务完成：更新 issue（status、modify_time）+ 写 issue_log + 落附件元数据。非法流转（如对已关闭问题 approve）一律拒绝。

**排序白名单**（`sortField`，共 8 项，防注入）：`title`、`severity`、`status`、`deadline`、`createTime`、`modifyTime` 映射实体列；`inspectorName`/`assigneeName` 为人名列，按显示名（`real_name`，空则回退 `username`）字典序排序——相关子查询取排序键，不在列表 SQL join `sys_user`。

**ErrorCode 分段**：10xxx 系统（10000 系统异常）；20xxx 认证权限（20001 未登录/无效 token（NotLoginException）、20002 无角色权限（NotRoleException）、20003 用户名或密码错误）；30xxx 业务（30002 用户名已存在、30003 用户被引用禁删、30004 非法状态流转、30005 非该问题整改人、30006 退回意见必填、30007 参数非法、30008 附件超限/类型不符、30009 问题不存在、30010 用户不存在、30011 旧密码错误、30012 附件不存在）。以 `common/ErrorCode` 枚举为准。

### 4.4 附件 `AttachmentController`

| Method | Path | 角色 | 请求 | 响应 | 说明 |
|---|---|---|---|---|---|
| GET | `/api/attachments/{id}` | 登录 | `?download=true` 可选 | 文件流 | 默认 inline（图片浏览器直接预览）；`download=true` 时 `Content-Disposition: attachment`，文件名 RFC 5987 编码 |

上传不设独立端点——附件永远随操作接口提交（`files` part），避免"孤儿附件"。

---

## 5. 目录层级

```
demo/
├── docs/                             # 需求与技术方案（本文件 canonical + clarifications.md）
├── openspec/                         # 规范与变更
├── server/                           # Spring Boot 后端
│   ├── pom.xml                       # SB 4.1 parent；webmvc/validation/MP-boot4/sa-token-boot4/jbcrypt
│   └── src/main/
│       ├── java/com/issueloop/
│       │   ├── IssueLoopApplication.java
│       │   ├── config/               # MybatisPlusConfig(分页+填充), SpaWebConfig(SPA转发)
│       │   ├── security/             # SaTokenConfig(SaInterceptor+放行login), StpInterfaceImpl(角色加载), PasswordHasher(jbcrypt)
│       │   ├── common/               # Result, ErrorCode, BusinessException, GlobalExceptionHandler(含 Sa-Token 异常映射)
│       │   ├── controller/           # AuthController, UserController, IssueController, AttachmentController
│       │   ├── service/              # 接口 + impl/（AuthService, UserService, IssueService, AttachmentService）
│       │   ├── mapper/               # UserMapper, IssueMapper, IssueLogMapper, AttachmentMapper（均 extends BaseMapper，无 XML）
│       │   ├── entity/               # User, Issue, IssueLog, Attachment
│       │   ├── dto/                  # auth/ user/ issue/（请求响应 DTO）
│       │   └── enums/                # Role, IssueStatus, Severity, LogAction
│       ├── resources/
│       │   ├── application.yml       # 数据源(环境变量可覆写)、multipart 10MB、静态资源 file:/app/static、sa-token 配置
│       │   ├── schema.sql
│       └── src/test/java/...         # AuthFlowTest, IssueFlowTest(全链路+非法流转+权限), OverdueTest, AttachmentTest
├── web/                              # Vue3 前端 + e2e
│   ├── package.json                  # npm run dev / build / e2e
│   ├── vite.config.ts                # dev proxy /api→8080
│   ├── playwright.config.ts          # baseURL http://localhost:8080
│   ├── tests/e2e/issue-loop.spec.ts  # 主链路 e2e
│   └── src/
│       ├── main.ts, App.vue
│       ├── router/                   # 路由 + 登录守卫 + 角色菜单
│       ├── stores/auth.ts            # token + user（localStorage 持久化）
│       ├── api/                      # axios 实例(拦截器) + auth.ts/user.ts/issue.ts
│       ├── types/                    # 与后端 DTO 对齐的 TS 类型、枚举常量表(code→文案/颜色)
│       ├── views/                    # LoginView, IssueListView, IssueDetailView, UserManageView
│       └── components/               # IssueFormDialog(登记), ActionPanel(动作面板), LogTimeline(日志), FileUpload(封装)
├── Dockerfile                        # 三阶段：node build web → maven build server → jre 运行
├── docker-compose.yml                # app 服务, 8080:8080, 命名卷 issueloop-data:/data
├── build.sh / run.sh                 # docker compose build / up -d 的薄封装（一键构建/运行）
├── .gitignore                        # target/ node_modules/ dist/ data/
└── README.md                         # 结构说明、初始化、构建、运行、测试、默认账号
```

**Docker 要点**：`node:20-alpine` 产出 `web/dist` → `maven:3.9-eclipse-temurin-21` 产出 jar → `eclipse-temurin:21-jre` 只带 jar + `dist→/app/static`；`ENV TZ=Asia/Shanghai`、`ENTRYPOINT java -Duser.timezone=Asia/Shanghai -jar app.jar`；数据全部落 `/data`（SQLite + uploads），compose 挂命名卷 `issueloop-data`（不用 `./data` bind-mount：macOS VirtioFS 不支持 WAL 跨进程共享 mmap，见 README）。
**SPA 路由**：Spring 静态资源 `file:/app/static/` + 通配 controller 把非 `/api`、非静态资源的路径 forward 到 `index.html`（深链 `/issues/3` 刷新不 404）。
**开发模式**：`mvn spring-boot:run`（8080，库文件 `./data/`）+ `npm run dev`（5173，proxy `/api`）。
**Sa-Token 配置**（application.yml）：`sa-token: token-name: Authorization`、`token-prefix: Bearer`、`timeout: 86400`、`is-read-cookie: false`、`is-log: false`。

---

## 6. 前端页面与操作矩阵

| 路由 | 页面 | 可见角色 |
|---|---|---|
| `/login` | 登录 | 匿名 |
| `/` | 问题列表（筛选条 + el-table + 分页 + 「登记问题」按钮） | 登录 |
| `/issues/:id` | 问题详情（基本信息 + 附件 + 动作面板 + 日志时间线） | 登录 |
| `/users` | 用户管理（表格 + 新增/编辑对话框 + 重置密码 + 删除确认） | 检查人 |

详情页三区块布局（2026-08-18 用户修订）：**基本信息**（含登记附件）｜**整改结果**（最近一次「提交整改」的说明与佐证附件，独立展示）｜**处理日志**（时间线仅记录流转：动作/人/时间/状态从→到/说明文字，不再内嵌附件）。

**动作面板矩阵（按钮 = 角色 × 状态）**——后端同规则强校验，前端只是收敛入口：

| 状态 | 任意检查人 | 被指派整改人 |
|---|---|---|
| 待整改(1) | 关单 / 编辑（详情页） | 接收 |
| 整改中(2) | 关单 / 编辑（详情页） | 提交整改 |
| 待验证(3) | 验证通过 / 退回（意见必填）/ 关单 / 编辑（详情页） | - |
| 已关闭(4) | - | - |

> 2026-08-18 用户修订：独立「修改时限」动作取消，**改时限并入编辑**（编辑仅可改 描述/严重程度/时限，主题与整改人不可改，入口仅在详情页）；新增**直接关单**动作；列表页以页签单独罗列「待接收」任务。

列表行内：超期标红 tag（后端返回实时计算的 `overdue`）；点击主题进详情。中文 UI。

---

## 7. 分步开发计划（摘要，明细见 tasks.md）

| 阶段 | 内容 | 完成标准（verify） |
|---|---|---|
| 1. 后端骨架 | pinned 块入 CLAUDE.md、pom、schema.sql、实体/枚举/Mapper、Result/异常体系、MP 配置、种子账号 | 启动即建库建表；健康检查通；3 个种子用户存在 |
| 2. 认证与用户 | Sa-Token 集成（拦截器/StpInterface/配置）、login/me/logout/改密、用户 CRUD+重置+禁删 | 集成测试：登录成败、401/403、真注销、改密、禁删全绿 |
| 3. 问题主流程 | 登记指派、列表(筛选/搜索/排序/分页/超期)、详情、四动作+改时限、日志写入 | 集成测试：全链路(含退回)通过、非法流转/越权/缺退回意见全被拒 |
| 4. 附件 | 落盘/元数据、随操作上传、预览/下载、白名单+10MB | 集成测试：上传下载回读一致、超限/坏类型被拒 |
| 5. 前端 | 登录/布局/列表/详情(动作面板+时间线)/登记/用户管理/改密 | 双角色手工走查全流程无阻断 |
| 6. 交付 | Dockerfile/compose/脚本、README、git 里程碑提交、Playwright e2e | 干净机器 `docker compose up --build` 可用；`npm run e2e` 绿 |

依赖关系：1→2→3→4 严格串行（后端逐层依赖）；5 依赖 3/4 的接口稳定（可与 4 的收尾并行开发列表/登录部分）；6 收尾。3 是核心风险区（状态机+权限+超期），投入最多集成测试。

---

## Risks / Trade-offs

| 风险/取舍 | 缓解 / 升级路径 |
|---|---|
| **SB4 生态兼容坐标**：必须用专用 starter——`sa-token-spring-boot4-starter ≥1.45.0`、`mybatis-plus-spring-boot4-starter ≥3.5.14`；`spring-boot-starter-web` 已更名 `webmvc` | pom 一次钉对；MP 3.5.15 在 SB4 下有自动配置失效报告（baomidou Issue #7009），引入时验证，有问题先钉 3.5.14 |
| **Sa-Token 会话存内存**：容器/进程重启后登录态丢失，需重新登录 | demo 可接受；升级 = Sa-Token 持久化插件（sa-token-jdbc 接数据源，或 redis 插件） |
| SQLite 单写者并发锁 | 已开 WAL + busy_timeout=5000；demo 并发量无压力。真并发场景换 PG，schema 兼容 |
| SQLite 时间是 TEXT | 格式钉死 `yyyy-MM-dd HH:mm:ss` 全链路单一格式 + 全局时区；超期比较用应用层 `LocalDateTime.now()` 参数化（精确到秒）；跨日测试靠直接改库造数 |
| 无 Spring Security | Sa-Token 注解 + StpInterface 已覆盖登录/角色/注销；更细粒度权限（菜单/按钮级）或 OAuth 时再评估，路由层已隔离在 `security/` 包 |
| 排序字段拼接 SQL 注入面 | 白名单 map + order 仅 `asc/desc`，接口测试覆盖 |
| 用户名/真实名在列表 join 两次 | 数据量小可忽略；若变大改快照列（写穿） |
| 附件落盘与 DB 事务不一致 | 同事务提交元数据 + 事务内已落盘文件，失败回滚时 try/finally 删除已写文件；附件接口测试覆盖失败路径 |

## Migration Plan

Greenfield，无迁移。库文件不存在时由 schema.sql 幂等创建；回滚 = `docker compose down -v` 清命名卷后重新 `docker compose up -d`。

## Open Questions

无 —— 全部歧义已在 `docs/clarifications.md` 关闭（2026-08-18 修订：鉴权 Sa-Token、SB 4.1）。
