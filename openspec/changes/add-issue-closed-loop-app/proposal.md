# Change: add-issue-closed-loop-app

## Why

AI Coding 实战面试任务：端到端交付「问题闭环管理」全栈 Web 应用（可部署、可运行、docker 复现）。需求歧义已通过澄清会谈全部关闭（见 `docs/clarifications.md`，双方确认），现需要一个可直接执行的技术方案作为唯一实现基准。

## What Changes

从零构建整个应用（greenfield，仓库当前仅有文档）：

- **认证**：JWT 登录/退出/自助改密（`auth`）
- **用户管理**：检查人专属的用户增删改查、角色分配、密码重置、种子账号（`user-management`）
- **问题生命周期**：登记指派、四态状态机（待整改→整改中→待验证→已关闭，可退回）、操作权限边界、时限修改（`issue-lifecycle`）
- **问题列表**：四维筛选 + 关键字搜索 + 全列排序 + 服务端分页 + 超期判定（`issue-query`）
- **问题日志**：随操作自动记录的状态变更时间线（`issue-log`）
- **附件**：随操作上传、落盘存储、图片预览/下载（`attachment`）
- **交付**：单容器 Docker Compose、一键构建/运行/测试、README、Playwright e2e（`app-delivery`）

技术栈（澄清会谈确认 + 2026-08-18 用户修订）：Vue3 + TS + Element Plus 前端；Java 21 + **Spring Boot 4.1** + MyBatis-Plus（spring-boot4-starter）+ **Sa-Token 鉴权** + SQLite 后端；单容器多阶段构建。完整方案见 `docs/design.md`（canonical）。

## Impact

- **Affected specs**（全部为新增）：`auth`、`user-management`、`issue-lifecycle`、`issue-query`、`issue-log`、`attachment`、`app-delivery`
- **Affected code**：整个仓库从零搭建 —— `server/`（Spring Boot）、`web/`（Vue3 + e2e）、`Dockerfile`、`docker-compose.yml`、`build.sh`/`run.sh`、`README.md`、`git init`
- **需求基准**：`docs/clarifications.md`（30 条已确认结论）+ 原始需求文档；本提案不改变任何已确认结论
