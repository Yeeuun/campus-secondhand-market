# A/C 第二轮集成说明

## 第二轮范围与验证

本轮集成 C `ymz` 的 `3af6cfbb212e05965d4ad1df3343f5fc534b6006` 和 A `origin/zc` 的 `e4b795e420ee4fb8206ab9137c9057ead9a6af68`，保留第一轮 Session、CSRF、共享 Axios、路由守卫及统一布局；保留 A 个人简介、系统通知及聊天商品详情入口，C 订单快照、重复申请限制、详情、取消信息及通知事件。订单详情沿用共享 Axios，写请求沿用 CSRF。前端依赖维持 lockfile 中 Vite 7.3.8。

`M05OrderNoticeAdapter` 在 `m04.order.enabled=true` 时加载，同步将 12 个 M04 事件按名称映射到 M05 `OrderNoticeService`，返回会话 ID；不捕获异常或新开事务。M05 使用 `MANDATORY`，正式接入须确认同数据源和事务管理器。M04 默认关闭；启用时缺少必要 Bean 应启动失败，不提供空通知。`ACCOUNT_BANNED_CANCELLED` 仅保留契约，封禁批量取消未实现。

本轮使用 `npm ci`、`npm test`（21 项通过）、`npm run build`（Vite 7.3.8 通过），Maven 编译与 `M05OrderNoticeAdapterTest`（2 项通过，覆盖全部事件映射、返回值、异常及 MANDATORY 声明）通过。未连接数据库、运行迁移或开展正式业务联调；这些结果不能证明跨模块事务和业务链路已验收。

## 数据库草案与待接入事项

A 草案 V001/V002 创建 M01/M05 基础结构，V003 添加用户简介，V004 修改消息以支持系统通知，V005 添加并回填时间字段。这些版本均未冻结；团队需核对其他模块版本占用、现有结构及历史数据，避免重复加列和覆盖。M04 的 `database/local-test/m04/02_trade_order.sql` 与升级工具仅为隔离测试，并无已编号的正式订单迁移，故不能认定团队版本冲突已解决。正式订单迁移需确认版本、快照非空历史数据处理、取消字段、外键、索引及 ID 策略；不能使用本地 mock user/item 表替代正式表。

启用订单前需 B 提供商品锁定、售出、恢复及 M05 商品查询的正式适配器，确认与 A 共用同一事务管理器、数据库及一致商品行锁；验证真实 Session/CSRF、通知失败回滚、用户及商品状态、迁移和双账号链路。管理员取消的待交易恢复仍需 B/A 联合判断违规及卖家状态，E 负责管理员认证及审计。D 评价接口和封禁批量取消仍待对应模块；不得以测试适配器替代正式依赖。

M04 写入先锁商品再锁订单，随后 M05 再锁商品、按用户 ID 升序锁用户、锁会话和通知消息；批量申请按订单 ID 锁定。M05 普通发消息也按商品、用户、会话顺序；已读路径直接锁会话。静态检查未发现通知回调订单，但 B、E 及其他事务可能引入反向顺序，须核对所有调用路径、同一商品锁实现和数据库隔离级别，并做并发、死锁及重试验收。批量通知涉及多组买家用户锁，跨商品或跨业务的锁顺序尤需验证。

## 第一轮集成与回归测试说明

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
