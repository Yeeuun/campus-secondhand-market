# M01 登录与个人资料 MVP

- 负责人：A
- 职责：账号注册登录、身份状态和 Session 能力；其他模块依赖其认证上下文。
- 协作边界：被 M05、M08 及所有受保护接口依赖；具体认证与禁用接口由 A 确认。

## 分层约定

- `controller/`：HTTP 接口适配，不承载业务规则。
- `service/`：本模块用例和对外协作接口。
- `dto/`：请求、响应及跨模块数据对象。
- `entity/`：本模块持久化实体。
- `repository/`：本模块数据访问。

已实现校园邮箱验证码、自动注册／复用账号、Session／CSRF、本人资料、公开主页聚合边界、头像上传和封禁会话失效。本模块只负责后端，配套 Vue 页面见 frontend/README.md，不包含 M05 或其他业务模块。契约与测试记录在仓库 docs/m01/。

## 本机 MySQL 启动

1. 确认 MySQL 服务运行；设置 DB_URL、DB_USERNAME、DB_PASSWORD，或按数据库设计文档将本项目密码用 Windows DPAPI 保存到已忽略的 target。不要把口令发到聊天或写进仓库。
2. 仓库根目录执行 `./backend/scripts/Inspect-M01Database.ps1`，只读检查 campus_market 与现有表。
3. 无库时按 docs/DATABASE_ACCESS.md 建库；先协调编号，再应用 database/migrations/drafts/V001__m01_auth.sql。它是草案，应用不会自动执行；已有表不要重复运行。
4. 执行 `./backend/scripts/Start-M01Dev.ps1`。脚本显式启用 dev＋Mock，使用真实 MySQL，默认仅监听 127.0.0.1:8080。导入脚本先使用进程变量，再补用户级 URL／用户名与本项目 DPAPI 密码，不猜测密码；仅允许本机 campus_market 地址。

未提供 M01_VERIFICATION_SECRET 时，开发脚本生成随机 32 字节材料，用当前 Windows 用户 DPAPI 加密保存在 backend/target/m01-verification-secret.dpapi，重启复用，不输出明文。新 key 使旧验证码失效。target 下的文件仅为本机开发配置，mvn clean 会移除，届时需重新配置。也可自行安全设置 key 后运行 Maven。HTTPS 必须设置 SESSION_COOKIE_SECURE=true；正式启动不能使用开发脚本或开发 Mock。

真实 MySQL 验收：仓库根目录执行 `./backend/scripts/Test-M01MySql.ps1`。需先核对／应用两表迁移；它显式启用 M01MySqlAcceptanceTest，使用真实 MySQL、可控时钟与本地 Mock，以唯一 m01-it- 邮箱追加合成记录，不清空或删除表。测试结束保留数据和 target/mysql-acceptance-mailbox 收件文件；测试头像在 target/mysql-acceptance-uploads，与手工运行的 uploads 分开。默认 mvn test 未启用该变量时会跳过此套件，不能视为 MySQL 已验收。

## 无凭据的临时前端联调

在 backend 下执行：

```powershell
mvn spring-boot:test-run "-Dspring-boot.run.profiles=test" "-Dspring-boot.run.arguments=--server.address=127.0.0.1 --server.port=8080"
```

这是**显式测试服务器**，使用 src/test 下的 H2 内存库与公开的测试专用 key，只供本机合成数据联调；重启丢失账号与验证码，不代表真实 MySQL 验收。生产包不含 H2 或测试配置，不会自动回退。禁止用于公网和真实学生信息。

## Mock 收件与限制

必须同时满足显式 dev/test profile、M01_MOCK_MAIL_ENABLED=true，且没有 prod/production profile；违反条件启动失败。默认关闭 Mock，无真实 SMTP 时返回 503 MAIL_UNAVAILABLE，不自动降级。

没有 HTTP 验证码读取接口。dev 在 backend/target/m01-mailbox/ 写文件，test 在 backend/target/test-mailbox/。用本机文件管理器打开最新 .txt，根据 Recipient 核对，把 Code 填入表单／Postman。文件名为收件地址 SHA-256，同邮箱覆盖最后一次，最多 1000 个文件；超限返回投递失败。目录不能位于 UPLOAD_DIR 内。target 已忽略；不得将收件文件发到聊天、提交 Git 或对外映射。

文件读取依赖操作系统权限，运行账号应独占目录；共享电脑需收紧 ACL，测试结束自行清理。公网正式部署禁止 Mock。课程云联调必须使用隔离测试实例、合成数据、SSH 隧道／VPN／安全组限制访问，文件仅维护者可读，不提供验证码 HTTP 服务；不能直接暴露 dev 端口。

## 前端与协作

GET /api/v1/auth/csrf → 保留 Cookie 并携带 X-CSRF-TOKEN → 发码 → 本机文件收件 → 登录 → 重新获取 CSRF → 资料／上传／PATCH。退出失效当前 Session。使用同源或 Vite 代理；公开主页字段虽公开，仍按 SRS 要求登录。

Postman：docs/m01/CampusMarket-M01.postman_collection.json，按编号执行。上传选择 JPEG/PNG，再以返回 url 更新头像；头像暂定 2 MiB。其他模块注入 CurrentUserService，E 调用 AccountStatusService.setBanned，B/D 实现 ProfileQueries，具体签名见模块协作文档。

在 backend 下执行 `mvn test` 或 `mvn verify`，release=17。自动化使用可控 Clock、H2、MockMvc 和真实 Tomcat HTTP；实际 MySQL 验证状态见测试记录。
