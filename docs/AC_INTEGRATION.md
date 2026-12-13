# A/C 第一轮集成与回归测试说明

## 集成范围和验证状态

本分支从 M04/C `ymz` 的 `c6208900e1fb3e90911e9762f0d83f1d80b71799` 与 M01/M05/A `origin/zc` 的 `8989fd54700a31c9f72c99903794e3db493a05c9` 合并，合并提交为 `2935a38922a50ee6a5b3417d33ed0511d7d02254`。已接入 M01 Session 身份、订单 API 的共享 Axios/CSRF、受登录保护的 `/orders`、个人中心订单入口以及聊天商品卡片的下单弹窗。M04 默认关闭，页面使用真实接口。

集成时已通过 Maven 在线编译、`npm test` 20 项和 `npm run build`（Vite 7.3.8）。本轮未启动集成服务、未连接数据库，也未验证 Mock 邮件、真实 Session/CSRF 或浏览器业务链路。M04 此前在隔离库使用模拟 A/B 的结果不代表本次正式模块联调通过。

## 环境和数据库前置条件

- Java 17 目标，JDK 17 或更高版本；Maven 3.6.3 或更高版本，`mvn` 可在 PATH 调用。集成编译使用 JDK 21、Maven 3.9.16；首次需联网下载 Spring Security、Spring Mail 等依赖。
- Node.js 22.12 或更高版本，npm 随 Node 安装；集成检查使用 Node 24.14.1、npm 11.11.0、Vite 7.3.8。MySQL 8.x，连接使用 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 进程环境变量，密码不写入仓库。
- 建议组员使用独立的本机联调库 `campus_market_ac_dev`。必须先与 A/团队确认 M01 `user`、验证码表及 M05 会话/消息表的实际结构、迁移版本和数据来源；`database/migrations/drafts/` 中的 V001/V002 是草案，未冻结且不会自动运行。不要在已有业务库执行草案或覆盖数据。
- **不要执行 `database/local-test/m04/01_mock_dependencies.sql`**：它建立的模拟 `user`、`item` 不能代替 A/B 正式表，会与 A 的用户结构冲突。正式 M04 表迁移和 B 商品实现仍待确认。
- M01 启动需要不少于 32 字节的随机 `M01_VERIFICATION_SECRET`；Mock 仅限显式 dev/test，不能与生产配置混用。邮箱域默认 `mail.szpu.edu.cn`，可由 `CAMPUSMARKET_ALLOWED_EMAIL_DOMAINS` 配置。`dev` 配置绑定 `127.0.0.1`；不要公开本地 Mock 收件目录。

## 启动方式（尚未在本轮运行）

先在本机进程环境中提供数据库地址、用户名、密码及随机密钥，不要写入源码或文档。示例连接地址可设为 `jdbc:mysql://127.0.0.1:3306/campus_market_ac_dev?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai`；该地址仅指定目标，不能替代实际建库和团队确认的表结构。

`Start-M01Dev.ps1` 会读取环境变量或本机 DPAPI 凭据，选择 Mock 邮件并启动 Maven，但它调用的 `Import-M01LocalEnvironment.ps1` **仅允许库名 `campus_market`**。仅当确认该库是专用本机开发库且符合脚本要求时，可在仓库根目录执行：

```powershell
.\backend\scripts\Start-M01Dev.ps1 -MailMode Mock
```

建议的独立库 `campus_market_ac_dev` 会被上述脚本拒绝。使用该库时，先由使用者安全地在当前终端设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 和 `M01_VERIFICATION_SECRET`，然后从仓库根目录手动启动：

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:M01_MOCK_MAIL_ENABLED = 'true'
$env:M01_SMTP_ENABLED = 'false'
Push-Location backend
try { mvn spring-boot:run } finally { Pop-Location }
```

启动后通过登录页发送验证码，默认写入 `backend/target/m01-mailbox/`；文件名是收件地址的 SHA-256，文件内容包含收件地址和六位验证码，同一收件地址会覆盖旧文件。仅供本机测试，切勿提交或分享。可用 `M01_MOCK_MAILBOX_DIR` 改路径，但不能位于上传目录内。

另开终端，从仓库根目录运行：

```powershell
Set-Location frontend
npm install
npm run dev
```

Vite 默认监听 `http://127.0.0.1:5173`，严格占用该端口；`/api` 和 `/uploads` 代理至 `127.0.0.1:8080`。如修改后端端口，须同步调整开发代理。浏览器使用 Cookie 和 M01 CSRF，切勿注入测试身份请求头。

## 无 B 时可运行的范围

从当前依赖配置看，M01/M05 不因缺少 B 的 Bean 而必然启动失败：M05 默认提供不可用的商品查询降级实现，M01 的公开主页商品与评价查询是可选端口。实际启动仍要求数据库、必要配置及 M01 密钥可用；本轮未启动验证。缺少 B 时，新建商品会话的商品锁定返回 503，已有会话的商品信息不可用、会话可能只读；公开主页的商品区显示未接入，评价区也需要 D。M05 的开发商品目录仅是显式隔离测试能力，不是 B 正式适配器。

M04 `m04.order.enabled` 默认关闭：订单 GET/POST 在通过登录检查后返回 `503 ORDER_UNAVAILABLE`，关闭时 PUT 没有统一 503 路由。正式开启前须接入 B 的商品锁定、售出和恢复适配器，确认同数据源事务、正式订单迁移、用户/商品结构和业务时区，并完成 Session/CSRF 与双账号验证。缺少 `OrderItemPort` 时强制开启会阻塞启动；不能用本地模拟商品替代正式 B。

## 给 A 同学的运行回归清单

在独立联调环境准备就绪后，记录环境、步骤及响应；依赖未接入时记录实际结果，不伪造成功：

1. **登录与安全**：Mock 邮件发送、读取本地验证码、登录、登出、Session 失效；检查 CSRF 缺失/失效、封禁账号响应及写操作不自动重放。
2. **个人中心**：资料加载、编辑与头像上传；点击“我的订单”进入 `/orders`，未登录访问应跳转登录，登录后返回订单页。
3. **公开主页**：检查用户资料、隐私边界和 B/D 未接入时的提示，不将未接入数据当成空的真实结果。
4. **聊天**：检查会话列表、历史、发送、已读及只读提示；缺 B 时记录商品查询不可用的实际响应。B 接入后再检查会话商品卡片及买家/卖家入口约束。
5. **订单入口**：M04 默认关闭时检查 `/orders` 服务不可用提示；聊天卡片仅买家、在售且会话可写时展示下单按钮。B 与迁移正式接入并启用后，再以两个真实 Session 测试创建、接单、拒绝、取消、双方确认、409 刷新、重复提交防护和持久化。

详细订单与模块契约见 [M04_INTEGRATION.md](M04_INTEGRATION.md)；M01 数据准备见 [M01 数据库设计](m01/M01-数据库设计.md)。
