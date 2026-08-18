## ADDED Requirements

### Requirement: 容器化一键构建与运行

系统 MUST 以单容器交付：多阶段 Dockerfile（前端构建产物由后端静态托管），`docker compose up --build` 一条命令在 Windows/Linux/macOS 复现整个系统（端口 8080）；SQLite 库文件与附件目录持久化到宿主机 `./data` 卷，重建容器数据不丢失。

#### Scenario: 干净环境一键启动

- **WHEN** 在全新克隆的仓库目录执行 `docker compose up --build`
- **THEN** 服务启动完成，浏览器访问 `http://localhost:8080` 得到登录页，种子账号可登录

#### Scenario: 数据持久化

- **WHEN** 创建问题后执行容器重建（`down` + `up`）
- **THEN** 问题数据与附件仍然存在

### Requirement: 一键端到端测试

仓库 MUST 提供一键 e2e 命令（`npm run e2e`），以 Playwright 覆盖主链路：双角色登录→登记→接收→提交→退回→再提交→验证关闭→列表筛选与超期核验→越权操作被拒。

#### Scenario: e2e 全绿

- **WHEN** 系统运行中执行 e2e 命令
- **THEN** Playwright 用例全部通过，退出码为 0

### Requirement: README 与脚本交付

仓库 MUST 包含 README（项目结构说明、环境要求与初始化、如何构建、如何运行、如何测试、默认账号表、开发模式说明）与一键构建脚本 `build.sh`、一键运行脚本 `run.sh`，并初始化为 Git 仓库按里程碑提交。

#### Scenario: 按 README 操作可复现

- **WHEN** 评审者按 README 从零执行构建与运行步骤
- **THEN** 系统成功启动且默认账号可登录
