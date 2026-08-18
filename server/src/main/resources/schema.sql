-- 问题闭环管理系统建表脚本（幂等，全部 IF NOT EXISTS）
-- 约定见 docs/design.md §3：状态/类型列 INTEGER；时间 TEXT 'yyyy-MM-dd HH:mm:ss'
-- 由应用层写入（MetaObjectHandler），禁止 DB 默认值（SQLite CURRENT_TIMESTAMP 是 UTC）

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
  severity     INTEGER NOT NULL CHECK (severity IN (1,2,3)),           -- 1一般 2严重 3紧急
  status       INTEGER NOT NULL DEFAULT 1 CHECK (status IN (1,2,3,4)), -- 1待整改 2整改中 3待验证 4已关闭
  inspector_id INTEGER NOT NULL,                         -- 登记人（检查人）
  assignee_id  INTEGER NOT NULL,                         -- 被指派整改人
  deadline     TEXT    NOT NULL,                         -- 'yyyy-MM-dd HH:mm:ss'（精确到秒，超期=deadline<now 无歧义）
  create_time  TEXT    NOT NULL,                         -- 登记时间
  update_time  TEXT    NOT NULL                          -- 仅状态变更时更新（登记为首次）
);
CREATE INDEX IF NOT EXISTS idx_issue_status      ON issue(status);
CREATE INDEX IF NOT EXISTS idx_issue_assignee    ON issue(assignee_id);
CREATE INDEX IF NOT EXISTS idx_issue_update_time ON issue(update_time);

CREATE TABLE IF NOT EXISTS issue_log (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  issue_id      INTEGER NOT NULL,
  operator_id   INTEGER NOT NULL,
  operator_name TEXT    NOT NULL,                        -- 快照（审计不可变）
  action        INTEGER NOT NULL CHECK (action IN (1,2,3,4,5,6,7,8)),  -- 1登记 2接收 3提交 4通过 5退回 6改时限(遗留) 7编辑 8关单
  from_status   INTEGER,                                 -- 登记时为 NULL
  to_status     INTEGER,                                 -- 修改时限(6)时为 NULL
  comment       TEXT,                                    -- 退回(5)时应用层必填
  create_time   TEXT    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_issue_log_issue ON issue_log(issue_id);

CREATE TABLE IF NOT EXISTS attachment (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  issue_id      INTEGER NOT NULL,                        -- 冗余列，详情页免 join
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
