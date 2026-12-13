# M04 本机隔离测试脚本

本目录仅供 JdbcTemplate 独立读写验证，**不是**团队正式迁移。`user`、`item` 是最小模拟依赖，不能替代 A、B 模块表结构；不要在已有业务库或共享库执行。

后续取得本机数据库账号并确认可执行后，先创建**独立的临时数据库**（名称由开发者自行选择），再按 `01_mock_dependencies.sql` → `02_trade_order.sql` → `03_seed.sql` 执行。脚本本身不建库、不含凭据。本阶段尚未执行。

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
