# 测试数据生成规则 · 问题闭环管理系统

> 适用范围：`scripts/demo-data.sh`、手工 curl 造数、e2e（Playwright）造数、直接 SQL 造数。
> 目的：杜绝违反业务不变量的脏数据（如「截止时间早于创建时间」）。
> 违反任何一条 **硬性不变量** 的数据禁止入库；造数脚本必须在结尾跑自检。

## 1. 硬性不变量（违反即脏数据）

| # | 不变量 | 说明 / 保证方式 |
|---|--------|----------------|
| 1.1 | **截止时间 > 创建时间（严格）** | API 路径由后端校验保证（拒绝 `<= 当前时刻`）；**绕过 API 的 SQL 造数必须同时回溯 `create_time`**，禁止只改 `deadline` |
| 1.2 | **整改完成时间 > 创建时间** | 状态机顺序保证（提交只能发生在登记/接收之后）；SQL 直改状态时须保证日志时间链单调递增 |
| 1.3 | **超期窗口 = 当前时刻 > 截止时间 且 未验收关闭** | 待整改/整改中/待验证 均计超时；已关闭永不算超期。造"超期"数据 = 回溯时间链让 `createTime < deadline < now` |
| 1.4 | **`modify_time` = 最后一次状态变化时间** | 编辑/改时限不动它；SQL 直改必须同步维护（含登记为首次写入） |
| 1.5 | **状态×动作序列合法** | 只能按 `待整改→接收→整改中→提交→待验证→(通过→已关闭 / 退回→整改中)`；直改状态必须补齐对应动作日志（action 与 from/to 一致） |
| 1.6 | **退回必须带意见** | action=5 的日志 `comment` 非空 |
| 1.7 | **action ∈ 1..8** | 1登记 2接收 3提交 4通过 5退回 6改时限(遗留) 7编辑 8关单；不造枚举外的值 |
| 1.8 | **角色/归属合法** | assignee 必须是整改人角色；接收/提交操作者必须是被指派人；检查人动作的操作者必须是检查人 |

## 2. 造「超期」数据的正确手法（唯一允许方式）

超期需要 `deadline < now`，而不变量 1.1 要求 `deadline > create_time`——因此**必须把整条时间链一起回溯**，而不是只把 deadline 拨到过去：

```sql
-- 例：造一条"3 天前登记、昨天截止、已超期 1 天、整改中"的数据（B2）
UPDATE issue SET create_time='<3天前> 09:00:00',      -- 登记
                 modify_time='<3天前> 10:30:00',      -- 最后状态变化（接收）
                 deadline='<昨天> 12:00:00'           -- 截止（> create_time ✓，< now ✓ 超期）
WHERE id=<id>;
UPDATE issue_log SET create_time='<3天前> 09:00:00' WHERE issue_id=<id> AND action=1;  -- 登记日志
UPDATE issue_log SET create_time='<3天前> 10:30:00' WHERE issue_id=<id> AND action=2;  -- 接收日志
```

禁止：`UPDATE issue SET deadline='昨天' WHERE ...`（单独执行即产生脏数据）。

## 3. 数据矩阵要求（覆盖度）

- 每个状态页签 **≥ 2 条**：待整改 ×2、整改中 ×3（含 1 条超期、1 条退回待改）、待验证 ×2（含 1 条退回后再提交）、已关闭 ×2（验证通过关闭 + 直接关单）。
- 分派覆盖**两个整改人**（数据隔离验证依赖此矩阵）。
- 时间线覆盖全部动作类型：登记/接收/提交/退回(带意见)/通过/编辑/关单。
- 主题带状态前缀 + 唯一后缀（时间戳），保证可重复执行、可按关键字精确命中。

## 4. 造数后自检（脚本必须执行，输出应为 0）

```sql
-- 脏数据 1：截止时间 <= 创建时间
SELECT COUNT(*) FROM issue WHERE deadline <= create_time;
-- 脏数据 2：日志动作越界
SELECT COUNT(*) FROM issue_log WHERE action NOT BETWEEN 1 AND 8;
-- 脏数据 3：退回无意见
SELECT COUNT(*) FROM issue_log WHERE action = 5 AND (comment IS NULL OR TRIM(comment) = '');
-- 脏数据 4：状态越界 / 整改人角色错误
SELECT COUNT(*) FROM issue WHERE status NOT BETWEEN 1 AND 4;
SELECT COUNT(*) FROM issue i JOIN sys_user u ON u.id = i.assignee_id WHERE u.role <> 2;
```

## 5. 其他注意

- 优先走 **API 造数**（`demo-data.sh` 的默认做法）——所有不变量由后端校验兜底；SQL 直改仅用于 API 无法表达的回溯场景（§2）。
- SQLite 直改通道：docker 部署下库在**命名卷**（宿主机上没有库文件），必须在容器内执行：
  `docker compose exec -T app sqlite3 /data/issueloop.db "<SQL>"`；本地开发模式（mvn 直跑）才用宿主机
  sqlite3 直连 `server/data/issueloop.db`。WAL 的跨进程共享 mmap 在 macOS bind-mount（VirtioFS）上
  不成立（宿主/容器互看不到对方已提交数据，甚至损坏库），因此部署一律用命名卷，不用 `./data` bind-mount。
- 旧格式数据（deadline 只有日期）读取按当天 00:00:00 兼容；重新生成数据时应使用完整 `yyyy-MM-dd HH:mm:ss`。
