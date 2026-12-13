# M04 本机隔离测试脚本

## V1.4 先咨询后下单

`OrderHttpCheck.MockDependencies` 的测试会话集合初始为空，只在本地测试进程中通过 `OrderHttpCheck.CONVERSATIONS` 显式登记 `(itemId,buyerId,sellerId)`，不存消息，不能用于正式运行。`OrderConversationCheck` 验证无会话、三方组合不匹配、已建立但无消息、失败无订单/通知、通知异常回滚和原有拦截；`OrderSnapshotCheck` 显式登记测试会话后回归快照及重复申请。仅运行于 `campus_market_m04_dev`，不修改正式库或共享库；测试创建保留 ID 为 981205 和 981204 的临时商品，预检不存在后创建，结束清理。

沿用下文的隔离库环境变量和 classpath，在仓库根目录执行：

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-conversation-check | Out-Null
javac --release 17 -encoding UTF-8 -cp $all -d backend/target/m04-conversation-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderConversationCheck.java database/local-test/m04/OrderSnapshotCheck.java
java -cp "backend/target/m04-conversation-check;$all" OrderConversationCheck
java -cp "backend/target/m04-conversation-check;$all" OrderSnapshotCheck
```

2026-12-13：`OrderConversationCheck` 23 项、`OrderSnapshotCheck` 28 项通过；测试服务已关闭，临时数据已清理。会话是测试内存记录，不代表正式 A 会话或真实 Session/CSRF 已联调。

## 商品快照与重复申请检查

本目录 SQL 为新建隔离测试表提供三个必填快照列、模拟商品字段及 `(item_id,buyer_id,status)` 索引。已有专用 `campus_market_m04_dev` 如使用旧结构，可在确认订单表为空、商品 100 在售且没有待保留数据后，运行 `SnapshotSchemaUpgrade` 执行一次增量升级；程序会检查目标库和原有数据，不删除或重建库。MySQL DDL 会自动提交，升级异常应先检查两张表的实际结构，不能盲目重跑。

V1.3 取消信息字段为可空列，历史取消数据不回填。旧隔离库可先确认 `DB_URL` 指向 `campus_market_m04_dev`，再单独编译并运行 `CancellationSchemaUpgrade.java`；该脚本只对本机隔离库执行 `ALTER TABLE trade_order ADD cancel_reason ..., ADD cancelled_at ...`，已存在两列时不会重复变更，发现半完成结构会停止。正式迁移不得使用此脚本。

V1.3 订单通知测试使用 `04_test_order_notice.sql` 定义**仅测试**事务记录表，外键随测试订单删除而级联清理。已有隔离库可运行 `OrderNoticeSchemaUpgrade.java`：程序只接受回环地址的 `campus_market_m04_dev`，要求 `trade_order` 当前为空，只创建测试表，不改订单结构或删除数据。运行程序前再次核对目标库及待保留订单；不得在共享或正式库执行。`OrderHttpCheck.MockDependencies` 的测试端口将 M04 通知写入该表，并支持在写入后注入异常以验证事务回滚；适配器不在 `backend/src/main`。

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
New-Item -ItemType Directory -Force backend/target/m04-schema | Out-Null
javac --release 17 -cp $cp -d backend/target/m04-schema database/local-test/m04/CancellationSchemaUpgrade.java database/local-test/m04/OrderNoticeSchemaUpgrade.java
java -cp "backend/target/m04-schema;$cp" CancellationSchemaUpgrade
java -cp "backend/target/m04-schema;$cp" OrderNoticeSchemaUpgrade
```

`OrderNoticeSchemaUpgrade` 会拒绝非目标数据库和非空订单表。执行后不要运行任何全库清理脚本；测试程序只删除自己创建的订单，并通过外键清理对应通知记录。

使用本页已有的 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 和编译后的 classpath，在仓库根目录执行：

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-http-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -encoding UTF-8 -cp $all -d backend/target/m04-http-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderSnapshotCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-http-check;$all" OrderSnapshotCheck
```

`OrderSnapshotCheck` 预检专用临时商品 ID 无记录后创建并清理，覆盖快照、篡改价格、同买家并发、不同买家、重试及快照写入失败回滚；请勿在共享库运行。旧测试数据的快照须按真实历史数据回填，不能对正式数据库使用本测试升级程序。

## 浏览器真实 HTTP/MySQL 联调（测试 A/B 依赖）

`OrderBrowserServer.java` 启动真实 Spring Boot 和 M04 路由，但只装配本目录 `OrderHttpCheck.MockDependencies`。服务端和测试 Vite 均只绑定 `127.0.0.1`。`vite.browser.config.mjs` 是测试专用 Vite 配置：它只从本机页面 URL 的 `m04TestUser=1|2|3` 向 `/api` 代理请求添加 `X-M04-Test-User`。1 是商品卖家，2、3 是买家。正式前后端代码均无该入口；此验证不覆盖正式 Session、CSRF 或团队 A/B 实现。

先确认独立库 `campus_market_m04_dev` 中无待保留订单、模拟商品 100 为 `on_sale`；通过本机进程环境提供 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`，不要把密码写入文件或命令。然后在仓库根目录执行：

```powershell
$mvn = 'C:\Users\U.Yi\.m2\wrapper\dists\apache-maven-3.9.16-bin\5grr65jo27hi51sujmtcldfovl\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -f backend/pom.xml -o -DskipTests compile dependency:build-classpath '-Dmdep.outputFile=target/m04-classpath.txt'
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-browser-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-browser-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderBrowserServer.java database/local-test/m04/OrderBrowserData.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-browser-check;$all" OrderBrowserData seed
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-browser-check;$all" OrderBrowserServer
```

另一个终端从 `frontend` 运行 `npm run dev -- --config ../database/local-test/m04/vite.browser.config.mjs`。用 Vite 实际显示的端口访问 `/orders?itemId=301&m04TestUser=2`，切换“真实接口”。301–305 是本地临时商品，可分别用于取消、拒绝、接单后取消、多申请和错误响应。切换身份时改 URL 的 `m04TestUser` 并重新选择真实接口。刷新页面会回到开发演示模式，须再次切换。页面 URL 的测试身份只供隔离代理使用。

结束前运行 `OrderBrowserData inspect` 记录本次创建的**准确订单 ID**及商品状态。只删除本次订单和 301–305 中本次创建的商品，按测试前记录恢复商品 100 的状态；不要按商品 ID 批量删除未确认归属的订单。停止两个服务进程。2026-12-13 浏览器实测创建并清理订单 79–84，临时商品 301–305 已删除，商品 100 恢复 `on_sale`，订单表复核为空。

本目录仅供 JdbcTemplate 独立读写验证，**不是**团队正式迁移。`user`、`item` 是最小模拟依赖，不能替代 A、B 模块表结构；不要在已有业务库或共享库执行。

首次在**独立的临时数据库**中，按 `01_mock_dependencies.sql` → `02_trade_order.sql` → `03_seed.sql` 执行。脚本本身不建库、不含凭据；不要用于团队正式迁移。

后端连接使用 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 环境变量。将 `DB_URL` 指向该临时库，再运行后续数据库读写验证；不要把凭据写入文件或命令历史。当前仓储假定数据库以 `AUTO_INCREMENT` 生成 BIGINT 订单 ID。正式 ID 策略、确认时间列名及审计字段待团队确认。

## 可重复执行的 JDBC 验证

`RepositoryJdbcCheck.java` 是不依赖测试框架的独立程序。它拒绝非本机 `campus_market_m04_dev` 的 `DB_URL`，在同一事务内验证插入、主键、字段映射、无记录查询、买卖双方分页与用户范围，最后回滚新插入的订单。此检查不清理或覆盖已有数据；建议在只包含上述模拟数据的专用库运行。

在本机终端设置 `DB_URL=jdbc:mysql://127.0.0.1:3306/campus_market_m04_dev?serverTimezone=Asia/Shanghai`、`DB_USERNAME`（本次为 `root`）和 `DB_PASSWORD`。密码只在本机交互输入或保存在本机进程环境中，不写入命令文件。随后于仓库根目录执行：

```powershell
$mvn = 'C:\Users\U.Yi\.m2\wrapper\dists\apache-maven-3.9.16-bin\5grr65jo27hi51sujmtcldfovl\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -f backend/pom.xml -o -DskipTests compile dependency:build-classpath '-Dmdep.outputFile=target/m04-classpath.txt'
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-check database/local-test/m04/RepositoryJdbcCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-check;$all" RepositoryJdbcCheck
```

本次实测：17 项检查通过；回滚后 `trade_order` 为 0 行。正式迁移和团队账号/商品表尚未验证。

## 创建与列表接口的隔离 HTTP 验证

`OrderHttpCheck.java` 在测试进程中添加**仅供测试的** A/B 适配器：`X-M04-Test-User` 模拟已登录身份，商品适配器对模拟 `item` 表执行 `SELECT ... FOR UPDATE`。该请求头和适配器不在 `backend/src/main` 中；此检查不能证明正式 Session、账号服务或真实商品服务已经联调成功。

沿用上文的 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`，并完成后端编译及 classpath 生成后，在仓库根目录运行：

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-http-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-http-check database/local-test/m04/OrderHttpCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-http-check;$all" OrderHttpCheck
```

程序只允许连接本机 `campus_market_m04_dev`，使用随机 HTTP 端口；结束时删除**本次创建**的订单并恢复模拟商品状态。运行前测试库应保持本目录脚本创建的模拟数据，不要在共享库运行。2026-12-12 实测 26 项 HTTP/MySQL 检查通过，清理后订单 0 行、商品 `on_sale`。

正式接入待确认：A 提供 Session 身份和账号状态方法，B 提供同数据源事务内的商品行锁与状态/归属方法；目前生产后端缺少这两个接口的实现，M04 订单路由默认关闭；显式开启而没有正式适配器时启动失败。`ITEM_NOT_FOUND`（404）与 `SELF_PURCHASE_FORBIDDEN`（403）为 M04 暂定错误码，需团队确认。

## 接单与拒绝的隔离验证

`OrderDecisionCheck.java` 复用 `OrderHttpCheck.MockDependencies` 的测试专用 A/B 适配器。按上文配置独立库的三个环境变量、编译后端并生成 classpath 后，运行：

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-decision-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-decision-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderDecisionCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-decision-check;$all" OrderDecisionCheck
```

2026-12-12 实测 30 项通过，含独立连接并发接单及商品更新后故障回滚。程序只删除本次创建的订单，并将模拟商品恢复为在售；运行前要求测试库中没有订单，避免影响既有数据。

## 取消与双方确认的隔离验证

`OrderLifecycleCheck.java` 复用测试专用 A/B 适配器，在独立测试库临时创建 101–107 号商品；若这些 ID 或订单数据已存在则停止。结束时仅删除本程序创建的订单和商品。按上文设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 并生成 classpath 后运行：

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-lifecycle-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-lifecycle-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderLifecycleCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-lifecycle-check;$all" OrderLifecycleCheck
```

2026-12-13 实测 48 项通过。测试中的 `X-M04-Test-User` 和商品适配器只在本地程序内；这不构成正式 A/B 模块联调。

## 72 小时自动完成验证

`OrderAutoCompletionCheck.java` 复用测试专用商品适配器，在独立库使用固定时间验证直接调用 `runOnce`，再重启 Spring 上下文，等待真实调度器补扫。测试期间创建 201–213 号临时商品及订单；运行前先确认这些 ID 和订单表为空，结束时只清理本程序新增的数据。按上文生成 classpath 后执行：

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-auto-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-auto-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderAutoCompletionCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-auto-check;$all" OrderAutoCompletionCheck
```

启用通知记录表后，`OrderLifecycleCheck`、`OrderDecisionCheck`、`OrderCollaborationCheck` 和 `OrderAutoCompletionCheck` 同时断言事件、收件人和次数；生命周期检查还会在测试通知已写入当前事务后注入异常，验证通知、订单取消和商品恢复一起回滚。完整检查必须使用本目录 test-only `MockDependencies`；适配器不在正式运行包。M04 开启而缺少正式 `OrderNoticePort` 时应启动失败。

2026-12-13 实测 16 项通过。直接调用覆盖固定 72 小时边界、每批 2 条、单条失败后继续、下一轮重试、重复扫描和并发；真正的 `@Scheduled` 线程在重启后处理了遗留到期单。默认门禁关闭的启动复核也通过：健康检查 200、订单 GET 503。此验证不代表正式 A/B 或 D 模块联调。


## B/D 内部协作验证

`OrderCollaborationCheck.java` 仅在独立库运行。它创建一个测试商品及六笔订单，由测试程序模拟 B 在同一事务中先锁商品、下架，再调用 M04 内部方法；同时检查回滚、系统取消来源、终态保护和 D 订单事实查询。结束时只清理自身创建的记录。运行前需将 `DB_URL` 指向 `campus_market_m04_dev`，并通过本机环境提供 `DB_USERNAME`、`DB_PASSWORD`，不要将密码写入仓库。

```powershell
$cp = (Get-Content backend/target/m04-classpath.txt -Raw).Trim()
$all = "backend/target/classes;$cp"
New-Item -ItemType Directory -Force backend/target/m04-collaboration-check | Out-Null
& 'D:\1\Java\jdk-21\bin\javac.exe' --release 17 -cp $all -d backend/target/m04-collaboration-check database/local-test/m04/OrderHttpCheck.java database/local-test/m04/OrderCollaborationCheck.java
& 'D:\1\Java\jdk-21\bin\java.exe' -cp "backend/target/m04-collaboration-check;$all" OrderCollaborationCheck
```

2026-12-13 实测 15 项通过。这里的 B 商品操作是本地测试程序，不是正式 B Service 联调。
