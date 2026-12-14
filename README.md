# 校园二手交易平台

Vue 3 + Spring Boot 单体应用 + MySQL。当前 `codex/integration-abcd` 合入 D 的 `lzy` 与 `team/integration/abc`，接通 M01–M07 的 Java 服务和前端入口。详细范围、验证结果及数据库准备见 [ABCD 整合说明](docs/INTEGRATION_ABCD.md)。

新建联调库使用 `database/migrations/drafts/` 的 V001–V009；这些是待团队冻结的整合草案。已有库需按现状另做增量迁移，不能重放建表脚本。应用不自动执行 SQL。

## 环境要求

| 工具 | 要求／验证版本 |
|---|---|
| Java | Java 17 兼容；已用 JDK 21.0.6 按 release 17 编译 |
| Maven | 3.6.3+；已用 3.9.16 |
| Node.js | 22.12+；已用 24.14.0，npm 11.9.0 |
| MySQL | 8.x；已验收 8.0.39，本机库名 campus_market |
| Windows Shell | Windows PowerShell 5.1 与 PowerShell 7；中文脚本保持 UTF-8 with BOM |

后端 Boot 3.5.16、JdbcTemplate；前端 JavaScript、Vue Router、Axios。模块间用 Java Service 协作，禁止 HTTP 自调或直接修改其他模块表。

## 数据库与 Windows 本地配置

以下从仓库根目录执行。每位组员使用自己的本机 MySQL 和账号，**无需其他成员的个人邮箱或授权码**。

1. 按 [数据库规范](docs/DATABASE_ACCESS.md) 检查／创建 campus_market 和自己的开发账号，不删除或重建已有库。
2. 配置本机连接，密码只在隐藏提示中输入：

```powershell
[Environment]::SetEnvironmentVariable('DB_URL', 'jdbc:mysql://127.0.0.1:3306/campus_market?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai', 'User')
[Environment]::SetEnvironmentVariable('DB_USERNAME', (Read-Host '本机 MySQL 用户名'), 'User')
New-Item -ItemType Directory -Force backend/target | Out-Null
Read-Host '本机 MySQL 密码' -AsSecureString |
  ConvertFrom-SecureString |
  Set-Content -Encoding UTF8 backend/target/m01-db-password.dpapi
```

3. 执行 `./backend/scripts/Inspect-M01Database.ps1`，只读检查现有表；它通过 Import-M01LocalEnvironment.ps1 导入本项目安全配置，不输出值。
4. **V001 编号尚未团队冻结。** database/migrations/drafts/V001__m01_auth.sql 只创建 M01 两表；先核对现有表、协调版本，再用本机数据库工具在正确库执行。已有表须比较并另作增量方案，不重放建表或删除数据；应用不自动迁移。详见 [M01 数据库设计](docs/m01/M01-数据库设计.md)。

DPAPI 仅当前 Windows 用户可解密，target 被 Git 忽略，mvn clean 后须重新配置。也可在当前进程安全注入 DB_URL、DB_USERNAME、DB_PASSWORD、M01_VERIFICATION_SECRET，不把秘密作为命令字面量共享。

## Mock 与 SMTP

Mock 开发启动：

```powershell
./backend/scripts/Start-M01Dev.ps1 -MailMode Mock
```

使用真实 MySQL、显式 dev Profile 和回环监听。申请验证码后从 backend/target/m01-mailbox/ 最新收件文件核对收件人并读取；没有 HTTP 收件接口。仅供本机或隔离测试，**正式部署禁止 Mock**。无凭据的 H2 备用联调见 [前端说明](frontend/README.md)，不能替代 MySQL 验收。

真实 SMTP 使用组员自己有权使用的账号，From 与认证账号一致：

```powershell
./backend/scripts/Configure-M01Smtp.ps1
./backend/scripts/Test-M01SmtpConnection.ps1
# 停止已有后端后，启动 SMTP 模式
./backend/scripts/Start-M01Dev.ps1 -MailMode Smtp
```

隐藏输入的新授权码与邮箱一起经 DPAPI 加密保存；不放进聊天、命令参数或仓库。连接测试不发送邮件。默认 smtp.qq.com:465，SSL、认证、证书身份校验开启；连接／读取／写入超时 3000/5000/5000 ms。SMTP 失败只返回 503，不降级 Mock。收件必须由使用者实际确认。环境覆盖、限流等见 [M01 README](backend/src/main/java/com/campusmarket/m01auth/README.md)。

## 前端

另一个终端从仓库根目录执行：

```powershell
cd frontend
npm ci
npm run dev
```

访问 http://127.0.0.1:5173；统一使用 127.0.0.1，Vite 将 /api 和 /uploads 代理到 http://127.0.0.1:8080，API 基础路径 /api/v1。Session Cookie 自动携带，写请求使用 CSRF，登录后重新领取令牌，401 返回登录。不要混用主机名或关闭 CSRF。

## Linux 云部署

Linux 不使用 Windows DPAPI 脚本。用部署平台环境变量或仅运行账号可读的配置文件（权限 600）注入 DB_URL、DB_USERNAME、DB_PASSWORD、M01_VERIFICATION_SECRET、CAMPUSMARKET_SMTP_USERNAME、CAMPUSMARKET_SMTP_AUTH_CODE、CAMPUSMARKET_SMTP_FROM。HMAC key 须为独立的至少 32 字节随机材料，不用测试 key。可用隐藏输入或服务管理器秘密配置，不能把密码写成 shell 命令字面量、提交或记录日志。

在 backend 执行 mvn package，用 Java 17+ 运行 target/campusmarket-backend-0.1.0-SNAPSHOT.jar。设置 SPRING_PROFILES_ACTIVE=prod、M01_SMTP_ENABLED=true、M01_MOCK_MAIL_ENABLED=false、SESSION_COOKIE_SECURE=true。发件主机／端口可用 CAMPUSMARKET_SMTP_HOST／CAMPUSMARKET_SMTP_PORT 覆盖，不关闭 TLS 验证。通过 UPLOAD_DIR 指定独立持久化目录并授权应用账号写入。

用 HTTPS 反向代理同源提供 frontend/dist、/api、/uploads，并配置 Vue history 回退。Vite dev/preview 不是生产服务器。当前 Session／来源限流为单实例内存状态，重启后重登；多节点、可信代理、云网络、备份和网关策略尚未验收。健康接口仅验证进程，必须另做真实 SQL 查询验证数据库。

## 测试与交付边界

- 在 backend 执行 `mvn verify`：隔离 H2／配置回归；真实 MySQL 和 SMTP 探测须显式启用，不把跳过视为通过。
- 在仓库根目录执行 `./backend/scripts/Test-M01MySql.ps1`：独立真实 MySQL 合成记录验收，不清空表。
- 在 frontend 执行 `npm test`、`npm run build`。
- 不要把会清空测试数据的旧 H2 测试改指真实库。普通回归不会主动发送邮件。

M01 独立登录／资料／头像／MySQL／SMTP 收件闭环已验收。integration/ab 中 A/B Java 适配已接入；真实 MySQL A/B 验收、C 订单、D 评价及 E 分类／管理仍未完成。共享上传统一处理 avatar/item/review，范围和限制见 [A/B 集成说明](docs/INTEGRATION_AB.md)。

## ABCD 整合验证与演示

```powershell
./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','test')
cd frontend
npm ci
npm test
npm run build
```

正式前端从 `/` 进入，商品、订单、消息及个人主页共用 A 的登录态。订单卡片提供评价和举报，商品详情及用户主页提供举报。后端需要数据库迁移和 `M01_VERIFICATION_SECRET`，邮件仍按上文配置。

保留的 D 独立演示：运行 `./scripts/start-demo.ps1`，另开终端进入 frontend 执行 `npm run dev`，访问 `http://127.0.0.1:5173/demo.html`。此演示使用 H2 夹具和独立 Session，不用于证明真实 ABCD 全流程验收。
