## ADDED Requirements

### Requirement: 附件随操作上传

附件 MUST 随问题操作接口（登记/接收/提交/验证通过/退回）以 multipart 提交，单文件不超过 10MB，类型白名单：图片 + pdf/word/excel/txt；超限或白名单外的文件 SHALL 被拒绝并提示。文件落盘至数据卷 uploads 目录（UUID 存储名），元数据（原文件名、大小、类型、上传人、时间、关联问题与日志）入库。

#### Scenario: 上传合法附件

- **WHEN** 登记问题时附带一张图片与一份 PDF
- **THEN** 两个附件保存成功，详情页基本信息区可看到它们

#### Scenario: 超大文件被拒

- **WHEN** 上传超过 10MB 的文件
- **THEN** 操作被拒绝并提示大小超限，不产生任何落盘文件与元数据

#### Scenario: 非白名单类型被拒

- **WHEN** 上传 `.exe` 文件
- **THEN** 操作被拒绝并提示类型不允许

### Requirement: 附件查看与下载

登录用户 MUST 能查看/下载问题相关附件：图片在详情页直接预览（inline），其他类型提供下载；附件访问 MUST 经过登录校验；下载文件名使用原始文件名。

#### Scenario: 图片预览

- **WHEN** 用户在详情页点击图片附件
- **THEN** 图片在浏览器中直接展示（inline）

#### Scenario: 下载文档

- **WHEN** 用户下载一份 PDF 附件
- **THEN** 下载的文件内容与上传时一致且文件名为原文件名

#### Scenario: 匿名访问附件被拒

- **WHEN** 不携带 token 请求附件接口
- **THEN** 返回 HTTP 401
