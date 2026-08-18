## ADDED Requirements

### Requirement: Sa-Token 登录认证

用户 MUST 能以用户名 + 密码登录，成功后系统 SHALL 基于 Sa-Token 签发 token（24 小时有效）并返回 token 与用户基本信息；密码使用 BCrypt 校验。token 由前端存 localStorage，并以 `Authorization: Bearer <token>` 头携带。

#### Scenario: 登录成功

- **WHEN** 已存在的用户提交正确用户名与密码
- **THEN** 返回 `code=0`，data 含 token 与 `{id, username, realName, role}`
- **AND** 后续请求携带 `Authorization: Bearer <token>` 可访问受保护接口

#### Scenario: 登录失败

- **WHEN** 用户名不存在或密码错误
- **THEN** 返回业务错误码（30xxx）与统一错误提示，不区分"用户名错"与"密码错"

### Requirement: 全局登录门

除 `/api/auth/login` 外的所有 `/api/**` 接口 MUST 要求有效 Sa-Token 登录态（SaInterceptor 统一拦截）；缺失、伪造或过期的 token SHALL 返回 HTTP 401。

#### Scenario: 未携带 token 访问受保护接口

- **WHEN** 不带 Authorization 头请求 `GET /api/issues`
- **THEN** 返回 HTTP 401，前端被重定向到登录页

### Requirement: 退出登录（服务端注销）

系统 MUST 提供真注销能力：调用退出接口后 Sa-Token 服务端会话失效，原 token 立即不可用；前端同时清除本地 token 并返回登录页。

#### Scenario: 退出后原 token 不可用

- **WHEN** 用户调用退出接口后，仍以退出前的 token 访问受保护接口
- **THEN** 请求被 HTTP 401 拒绝

### Requirement: 自助修改密码

登录用户 MUST 能修改自己的密码，需提供旧密码且旧密码校验通过；成功后新密码生效（BCrypt 重新哈希）。

#### Scenario: 改密成功

- **WHEN** 用户提交正确旧密码与合法新密码
- **THEN** 密码更新成功，下次登录使用新密码

#### Scenario: 旧密码错误

- **WHEN** 用户提交的旧密码不正确
- **THEN** 返回业务错误，密码保持不变
