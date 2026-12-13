# D 模块需求覆盖与验证记录

2026-12-13 公共框架对齐：改用 CampusMarketApplication，M06/M07 分层、公共 ApiResponse、main Maven 坐标和 Spring Boot 版本；SQL 移入 migrations，内容不变。正式环境的跨模块依赖改为 Service 接口适配，演示夹具隔离。下文早期独立 JAR/宿主测试和 MySQL 结果为历史记录，不能代替此次重构验证；本次结果见文末。

2026-12-13 演示修复：历史订单均不可评价时，新增 demo 专用创建已完成订单入口，按当前账号实际资格显示订单标签，保留历史评价。新增后端演示订单回归、前端演示入口回归；当前H2全量26项、前端7项通过。正式生产接口和7天规则不变。浏览器用例先创建新订单，可在已有演示库重复运行。

验证日期：2026-12-06。依据正式基线 FR-P1-06-01～05、FR-P1-07-01～02 及软件设计联调补充。

## 需求覆盖

- FR-P1-06-01：订单参与人资格查询、完成后7天入口；后端再次判断资格，前端显示未完成、已评价、已过期状态。
- FR-P1-06-02：good/medium/bad 必选，文字≤200 Unicode字符，图片≤3；校验图片归属和用途；共享上传失败保留文字和成功图片。
- FR-P1-06-03：默认每分钟扫描，每批100条；只补缺失评价；按订单ID游标推进、单订单事务；启动后立即扫描到期记录。
- FR-P1-06-04：数据库唯一约束+订单行锁，每方一次；没有修改和追评接口；并发最多一条成功。
- FR-P1-06-05：按商品查询全部关联评价，按用户查询收到的评价；共享列表组件和分页。
- FR-P1-07-01：同一个举报表单通过 props 接入商品/用户/订单三类入口。演示壳展示商品入口，组件支持其他两类。
- FR-P1-07-02：举报人从Session取得，记录对象、关联订单、时间、原因、处理状态；同人同对象24小时复用记录，MySQL当前读+技术锁表防并发重复；E使用同一记录处置。

## 自动测试与实际运行

后端当前共25项执行（BoundaryTest继承并重复执行5项基础契约测试）；H2和真实MySQL各执行一轮全量回归。前端6项测试，另1项真实浏览器端到端流程。

- H2 2.3.232：接口、Session/CSRF、账号封禁、参与人权限、未知身份字段、200/201字边界、上传归属/用途/数量、分页、期限、并发评价、并发举报、24小时边界、默认好评106笔订单且人工评价不被覆盖、模块宿主自动发现、默认Port无Primary替换、缺少共享上传适配器安全失败。
- MySQL 8.0.44 / InnoDB / REPEATABLE READ：应用V001/V002迁移，运行同一组后端测试，包含8线程提交评价和举报。生产VARCHAR(200)实际保存200个emoji，验证utf8mb4和H2容量差异。
- Vitest：客户端Cookie/CSRF与错误码、multipart字段；上传失败项单独重传、保留成功图片与文本；举报携带目标及订单；列表旧请求不能覆盖新目标。
- Playwright + 本机Edge：真实demo Session → PNG上传及解码 → 评价提交 → 商品评价展示 → 举报提交；390px手机无横向溢出，1366px桌面截图已检查，无页面JS错误。
- Vite生产构建和后端普通依赖JAR/可运行exec JAR打包通过。

记录的两个真实缺陷：MySQL RR下举报去重旧快照导致两条记录，改为FOR UPDATE当前读后通过；普通配置条件Bean导致宿主替换冲突，改为Boot延后自动配置后通过。后续又补充了宿主忽略未知JSON时的请求校验测试。

## 复现命令

```powershell
./scripts/maven.ps1 -MavenArgs @('-f','backend/pom.xml','package')
cd frontend
npm ci
npm test
npm run build
```

MySQL测试必须使用可丢弃的独立库 `d_module_test`，测试会删除夹具数据，不可指向正式库。先由本地MySQL管理员创建该库，再按顺序执行：

1. `scripts/mysql-test-fixtures.sql`（仅测试的A/B/C最小表）。
2. `database/migrations/V001__d_review_report.sql`。
3. `database/migrations/V002__d_shared_foreign_keys.sql`。

```powershell
$env:SPRING_DATASOURCE_PASSWORD = '本地测试库密码'
./scripts/test-mysql.ps1 -JdbcUrl 'jdbc:mysql://127.0.0.1:33079/d_module_test?connectionTimeZone=Asia/Shanghai&characterEncoding=UTF-8' -DbUser '测试用户'
```

本次在独立33079测试实例执行，无需也未修改机器已有MySQL数据库。

E2E先用全新内存演示库启动后端，以避免不可修改评价导致重复运行失败：

```powershell
java -jar backend/target/campusmarket-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=demo '--spring.datasource.url=jdbc:h2:mem:e2e;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1'
# 另一终端
cd frontend
npm run test:e2e
```

## 验证范围与待团队联调

当前检查证明D独立模块可运行、生产SQL可在MySQL执行，并验证了自动装配边界。A/B/C/E尚未提供真实实现，所以不能据此声称团队端到端联调完成。

仍需接入：A的校园邮箱Session/CSRF和封禁逻辑，B/A的正式上传存储与归属凭据，C真实订单表及锁定事务，A/B页面嵌入组件，E管理员鉴权/处置/审计事务。邮件、支付、订单本身的状态流转不属于本次测试范围。

尚未开展1000商品性能压测、多实例定时任务协调及完整浏览器版本兼容性测试。单实例调度符合一期设计；不得把当前演示用例视为平台整体性能验收。需团队冻结的口径见联调说明末节。

## 2026-12-13 公共框架对齐验证

- 使用 main 相同的 Maven 坐标、Java 17 和 Spring Boot 3.5.16，最终 `package` 成功；公共可执行 JAR 为 `campusmarket-backend-0.1.0-SNAPSHOT.jar`。
- 后端 29 项测试全部通过（0 失败、0 错误、0 跳过）：在公共 CampusMarketApplication 中运行原有评价/举报/并发/期限用例，并验证健康检查、正式环境服务缺失时明确返回 503、演示控制器隔离、正式/测试适配 Bean 可由团队实现替换。
- 前端 7 项 Vitest 测试及 Vite 构建通过。
- 使用新公共 JAR、18080 独立端口和全新 H2 内存库，前端通过 15173 代理；现有 Playwright 浏览器流程 1 项通过，覆盖 Session、上传、评价、列表、举报及手机布局。
- V001/V002 仅移动至 `database/migrations/`，内容与重构前提交逐份核对一致；未连接或修改实际 MySQL 数据库，本次没有重新执行历史 MySQL 专项测试。
- 本机旧演示 JAR 被占用，首次 `clean` 无法删除旧 JAR；保留旧进程/文件，仅清理 target 内生成目录后重编译，验证产物中无旧 D 包或旧启动器。正常使用 `clean` 前应关闭占用该目录 JAR 的演示程序。
- A/B/C/E 在本分支仍为骨架，正式环境需要其真实 Service 适配及评审后的数据库迁移，尚未完成团队全流程验收。
