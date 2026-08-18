# Tasks · add-issue-closed-loop-app

> 顺序执行；每阶段末的 verify 不通过不进入下一阶段。`spec delta` 引用 `openspec/changes/add-issue-closed-loop-app/specs/<capability>/spec.md`。

## 1. 后端骨架（specs 依赖：全部）

- [x] 1.1 把 `docs/design.md` §2「Architecture (pinned)」原样写入项目根 `CLAUDE.md` 的 `## Architecture (pinned)` 节
- [x] 1.2 `git init` + `.gitignore`（target/ node_modules/ dist/ data/ *.db）+ 首次提交
- [x] 1.3 `server/pom.xml`：Spring Boot **4.1** parent + `spring-boot-starter-webmvc` + Validation + `mybatis-plus-spring-boot4-starter` 3.5.14+（注意 baomidou Issue #7009 的 SB4 自动配置坑）+ sqlite-jdbc + `sa-token-spring-boot4-starter` 1.45.0+ + `org.mindrot:jbcrypt` 0.4 + lombok；`schema.sql`（docs/design.md §3 四表）；`application.yml`（数据源 URL 环境变量可覆写、默认 `./data/issueloop.db`、multipart 10MB、`file:/app/static` 静态资源、Hikari `journal_mode=WAL`/`busy_timeout=5000`、sa-token：token-name=Authorization/prefix=Bearer/timeout=86400/禁 Cookie）
- [x] 1.4 `common/`：`Result<T>`、`ErrorCode`（分段按 design §4.3）、`BusinessException`、`GlobalExceptionHandler`
- [x] 1.5 `enums/` 四枚举 + `entity/` 四实体 + `mapper/` 四 Mapper（`MetaObjectHandler` 填充审计列；MP 分页拦截器 `DbType.SQLITE` + 逻辑驼峰映射）
- [x] 1.6 种子 `ApplicationRunner`：`sys_user` 为空时插入 inspector/rectifier1/rectifier2（密码 123456，BCrypt）
- [x] 1.7 **verify**：`mvn test` 空 Tests 通过 + 启动后 `./data/issueloop.db` 存在、四表已建、3 个种子用户（SQLite CLI 查证）；提交 git

## 2. 认证与用户管理（specs: auth, user-management）

- [x] 2.1 `security/`：`SaTokenConfig`（注册 `SaInterceptor` 拦 `/api/**`、放行 `/api/auth/login`）、`StpInterfaceImpl`（查 sys_user.role 映射 Sa-Token 角色名 INSPECTOR/RECTIFIER，实时生效）、`PasswordHasher`（jbcrypt `BCrypt.hashpw/checkpw`）；`GlobalExceptionHandler` 映射 `NotLoginException`→401(20001)、`NotRoleException`→403(20002)
- [x] 2.2 `AuthController`：login（`StpUtil.login(id)` 后返回 token + 用户信息）/ me（`StpUtil.getLoginIdAsLong()` 查库）/ logout（`StpUtil.logout()` 服务端真注销）/ PUT password（旧密校验）
- [x] 2.3 `UserController`（全 `@SaCheckRole("INSPECTOR")`）：分页列表（keyword/role 筛选）、新增（username 唯一 + 角色分配）、编辑（realName/role）、删除（引用检查拒绝）、reset-password→123456、options 下拉
- [x] 2.4 集成测试 `AuthFlowTest`/`UserFlowTest`：登录成败、无 token 401、logout 后原 token 401（真注销）、整改人访问用户管理 403、改密旧密错误拒绝、删被引用用户拒绝
- [x] 2.5 **verify**：`mvn test` 全绿；Swagger/手 curl 走一遍 login→me；提交 git

## 3. 问题生命周期（specs: issue-lifecycle, issue-query, issue-log）

- [x] 3.1 `IssueService` 登记事务：校验 assignee 为整改人、deadline ≥ 今天 → 建 issue(status=1) + REGISTER 日志（同事务）；附带 GET /api/issues 基础分页（join 人名 + Java 实时超期标记），筛选/排序/详情留 3.3/3.4
- [x] 3.2 四动作 + 改时限：Service 内「前置状态 + 角色/归属」双校验（违者 `BusinessException`，含退回意见必填），同事务更新 issue（status + update_time 仅此时写）+ 写日志；附列表行内动作按钮（角色×状态矩阵）与 scripts/demo-data.sh 状态机演示数据
- [x] 3.3 列表查询：LambdaQueryWrapper 全 lambda 筛选（超期=lt(deadline,today)+ne(status,4)，零裸 SQL）、排序 SFunction 方法引用白名单、人名 stream 批量填充（2026-08-18 用户指示重写，删除 XML）
- [x] 3.4 详情：基本信息 + 全部日志倒序（附件字段阶段 4 扩展）；2026-08-18 用户修订：新增 edit(7)/close(8) 动作——编辑仅详情页、只改描述/严重程度/时限，检查人可直接关单
- [ ] 3.5 集成测试 `IssueFlowTest`：全链路 登记→接收→提交→退回→再提交→通过关闭；非法流转（重复接收/对已关闭 approve/退回缺意见）、非被指派整改人操作、检查人尝试接收 全部被拒；`OverdueTest`：构造过期 deadline 验证 overdue 筛选与已关闭不超期
- [ ] 3.6 **verify**：`mvn test` 全绿（状态机与权限测试用例数 ≥ 10）；提交 git

## 4. 附件（specs: attachment）

- [x] 4.1 `AttachmentService`：扩展名白名单（图片/pdf/doc(x)/xls(x)/txt）+ 大小 ≤10MB + content-type 复核；UUID 存 `/data/uploads`；元数据同事务入库；失败清理已写文件
- [x] 4.2 动作接口接入 `files` part（登记/接收/提交/通过/退回 multipart 化；编辑/关单保持 JSON）
- [x] 4.3 `AttachmentController`：`GET /api/attachments/{id}`（默认 inline 预览，`?download=true` 下载，RFC5987 文件名）
- [x] 4.4 集成测试 `AttachmentTest`：上传→下载内容一致；>10MB 与白名单外类型被拒（30xxx）
- [x] 4.5 **verify**：`mvn test` 全绿；提交 git

## 5. 前端（specs: 全部 UI 落地）

- [x] 5.1 脚手架：Vite + Vue3 + TS + Element Plus + Pinia + Router；axios 实例（token 拦截器、401 跳登录、错误 message 统一提示）；登录守卫
- [x] 5.2 登录页 + 主布局（header 用户信息/退出/改密对话框、侧边菜单按角色显隐）
- [x] 5.3 问题列表页：筛选条（状态/严重程度/整改人/是否超期 + 关键字）、el-table 全列排序、分页 20、超期红 tag、「登记问题」对话框（表单 + 附件上传 + 整改人/时限）
- [x] 5.4 问题详情页：基本信息 + 登记附件（图片预览/下载）、动作面板（design §6 矩阵：弹窗含说明输入 + 附件上传，退回意见必填）、日志时间线（人/动作/状态从→到/说明/附件/时间）
- [x] 5.5 用户管理页：表格 + 新增/编辑（角色分配）+ 重置密码确认 + 删除确认（后端拒绝时展示原因）
- [x] 5.6 **verify**：双账号完整链路含退回路径由 6.3 e2e 自动化覆盖（另加 pageerror 断言 = 控制台无未捕获异常），全绿

## 6. 交付与 e2e（specs: app-delivery）

- [x] 6.1 `Dockerfile` 三阶段 + `docker-compose.yml`（8080、命名卷 issueloop-data——原 `./data:/data` bind-mount 因 WAL 跨进程 mmap 在 macOS VirtioFS 失效而改，见 docs/test-data-rules.md §5、TZ、healthcheck）+ `build.sh`/`run.sh`（检查→更新→启动：docker/compose 可用性、8080 占用拦截、源码时间戳触发自动重建、健康等待与信息打印）
- [x] 6.2 SPA 深链转发（`SpaWebConfig`：非 /api 未命中静态资源回退 index.html，回退资源须真实存在；/api 由登录门优先拦截不受影响）
- [x] 6.3 `web/` Playwright：`playwright.config.ts` + `tests/e2e/issue-loop.spec.ts`（登录→登记→接收→提交→退回→再提交→关闭→列表筛选/超期核验→退出→整改人越权操作被拒）
- [x] 6.4 `README.md`：项目结构、环境要求、初始化、一键构建、一键运行、一键 e2e、默认账号表、开发模式
- [x] 6.5 **verify**：干净重置 `docker compose down -v && docker compose up -d --build`（库在命名卷，替代 rm -rf data）后 API 冒烟 + SPA 深链 + `npm --prefix web run e2e` 9/9 全绿；最终 git 提交 + tag `v1.0.0`
