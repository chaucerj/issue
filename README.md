# 问题闭环管理系统 · IssueLoop

检查人登记问题 → 整改人接收 / 整改 / 提交 → 检查人验证通过关闭（或退回重改）的问题闭环管理系统。
单容器交付：Spring Boot 4.1（SQLite · MyBatis-Plus · Sa-Token）+ Vue 3（TypeScript · Element Plus），Docker 一键构建运行。

## 项目结构

```
├── build.sh              # 一键构建：环境检查 + docker compose build
├── run.sh                # 一键运行：构建（Docker 层缓存）→ 启动 → 等待健康 → 打印访问信息
├── Dockerfile            # 三阶段构建：前端 → 后端 → 单容器运行层（静态资源 + API 同端口）
├── docker-compose.yml    # app 服务（8080）+ 命名卷 issueloop-data（SQLite 库与附件）
├── server/               # 后端：com.issueloop，controller → service → mapper 分层
├── web/                  # 前端：Vue3 + Pinia + Element Plus；tests/e2e 为 Playwright 用例
├── scripts/demo-data.sh  # 演示数据：经真实 API 生成覆盖全部状态的样例（含超期链路）
├── docs/                 # design.md（设计文档）/ test-data-rules.md（造数规则）
└── openspec/             # 变更提案与规格（见 openspec/AGENTS.md）
```

## 环境要求

- **Docker Desktop**（含 compose v2 插件）——构建、运行、e2e 只需这个
- 开发模式另需：JDK 21 + Maven 3.9、Node 20+
- e2e 另需：Node 20+（npm）

## 初始化 / 一键构建

```bash
./build.sh    # 环境检查 + 构建镜像 issueloop:latest（首次需下载依赖，约数分钟）
```

## 一键运行

```bash
./run.sh      # 构建并启动（层缓存命中时秒级完成）；启动后等待 /api/ping 健康
```

浏览器打开 <http://localhost:8080>，用默认账号登录即可。

```bash
docker compose logs -f      # 日志
docker compose down         # 停止（数据保留在命名卷 issueloop-data）
docker compose down -v && docker compose up -d   # 彻底重置数据（清空库与附件）
```

> 库与附件存放在 Docker **命名卷**而非 `./data` bind-mount：SQLite WAL 的跨进程共享 mmap
> 在 macOS VirtioFS bind-mount 上不成立（容器外/内互不可见对方已提交数据）。查库请用：
> `docker compose exec -T app sqlite3 /data/issueloop.db "<SQL>"`（详见 docs/test-data-rules.md §5）

## 一键 e2e

前置：应用已在 8080 运行（`./run.sh`）；首次执行需安装依赖与浏览器：

```bash
cd web && npm install && npx playwright install chromium && cd ..
npm --prefix web run e2e
```

- 用例 `web/tests/e2e/issue-loop.spec.ts`：登录→登记→接收→提交→退回→再提交→关闭→时间线核验→
  列表筛选→超期核验→退出登录→整改人越权 403，共 9 条串行；主题带唯一后缀，可重复执行
- 覆写目标地址：`E2E_BASE_URL=http://其它地址:端口 npm --prefix web run e2e`
- 超期造数通过容器内 sqlite3 回溯时间链（本地开发模式可用 `E2E_DB=<库文件>` 指定），
  两者都不可用时该用例自动跳过，其余照常

## 默认账号

首次启动自动播种（`APP_SEED_ENABLED=false docker compose up -d` 可关闭）：

| 用户名 | 密码 | 角色 | 能力 |
|---|---|---|---|
| `inspector` | `123456` | 检查人 | 登记 / 验证通过 / 退回 / 关单 / 用户管理 |
| `rectifier1` | `123456` | 整改人甲 | 被指派问题的接收 / 提交整改 |
| `rectifier2` | `123456` | 整改人乙 | 同上（数据隔离演示用） |

## 演示数据

```bash
./scripts/demo-data.sh    # 每个状态页签 ≥2 条，含超期、退回链；可重复执行
```

生成规则与硬性不变量见 `docs/test-data-rules.md`。

## 开发模式

先停容器（端口冲突）：`docker compose down`，然后：

```bash
mvn -f server/pom.xml test               # 后端测试
cd server && mvn spring-boot:run         # 后端 :8080，库文件 server/data/
cd web && npm install && npm run dev     # 前端 :5173，/api 代理到 8080
```

代码约定（分层、错误码、时间格式等）见根目录 `CLAUDE.md` 的「Architecture (pinned)」一节。
