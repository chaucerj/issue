# Design · add-issue-closed-loop-app

> **完整技术方案见 `docs/design.md`（canonical，含技术选型、表结构 DDL、API 清单、目录层级、分步计划、pinned 锁定块）。** 本文件只记录提案级决策与修订，避免双份漂移。

## 决策摘要

- 技术栈：Vue3 + TS + Element Plus / Spring Boot 4.1 + Java 21 + MyBatis-Plus（spring-boot4-starter）+ SQLite；单容器 Docker Compose。
- 鉴权：**Sa-Token**（`sa-token-spring-boot4-starter` ≥1.45.0，token 放 `Authorization: Bearer`，退出为服务端真注销）；密码哈希 **jbcrypt**（不引 spring-security-crypto）。
- 状态机集中收口在 `IssueServiceImpl`（前置状态 + 角色归属双校验）；超期查询时实时计算（SQL 表达式）。
- SQLite 时间全应用层填充（TEXT + Asia/Shanghai），禁 DB 默认值。

## 修订记录

- 2026-08-18（用户指示）：弃 spring-security-crypto / jjwt，改 Sa-Token；Spring Boot 3.x → 4.1.x（starter 相应用 `sa-token-spring-boot4-starter` / `mybatis-plus-spring-boot4-starter` / `spring-boot-starter-webmvc`）；完整方案输出至 `docs/design.md`。
