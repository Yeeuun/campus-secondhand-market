# M04 订单与交易 模块骨架

- 负责人：C
- 职责：购买申请、接受/拒绝/取消、交付确认及订单状态流转。
- 协作边界：调用 M02 协调商品状态；订单完成状态供 M06 评价使用；管理员取消能力由 C 提供给 M08。

## 分层约定

- `controller/`：HTTP 接口适配，不承载业务规则。
- `service/`：本模块用例和对外协作接口。
- `dto/`：请求、响应及跨模块数据对象。
- `entity/`：本模块持久化实体。
- `repository/`：本模块数据访问。

## 已完成的纯 Java 规则

- `OrderStatus`、`CancelBy` 保留设计规定的五种订单状态与四种取消来源字符串值；尚未加入持久化注解。
- `OrderStateRules` 校验接单、拒绝、取消、完成、系统关闭待确认订单的合法状态边；终态不能重新进入交易流程，拒绝与取消保持区分。
- `OrderAppointmentRules` 在创建与接单时分别校验预约时间严格晚于传入的当前时间；创建时要求地点非空白且不超过 100 字符。
- `OrderParticipantRules` 限制订单查看、普通取消和完成确认由买卖双方执行，接单与拒绝仅由卖家执行；缺失身份和无关用户分别报错。管理员取消仅提供给 E 调用的内部 Service，不开放用户接口。

规则不代替 Session 身份获取、商品状态、双方确认时间、数据库事务等业务校验。参数错误、缺失身份、越权和状态冲突的异常，待 HTTP 层分别映射到 400、401、403、409。

验证记录：后端 Maven 按 Java 17 目标编译成功；独立临时 Java 程序检查状态规则 27 项、预约和参与者规则 30 项，均通过。当前团队 POM 未引入测试框架，因此临时验证程序未加入仓库。

新增跨模块方法、字段和状态前，由相关模块负责人先确认 `docs/INTEGRATION.md`。模块不得直接修改其他模块的数据表。

## 基础订单接口（待 A/B 联调）

`POST /api/v1/orders` 创建 `pending_confirm` 申请；`GET /api/v1/orders` 按当前用户的 buyer/seller 身份分页查询。M04 只维护 `trade_order`，通过 `OrderIdentityPort` 获取可信身份和账号状态，通过 `OrderItemPort` 在同一数据源事务中锁定商品并复核状态；正式实现须由 A/B 模块提供。当前没有 A/B 正式实现。

订单 Service 和 Controller 由 M04 专属 `m04.order.enabled=true` 条件开关加载。默认关闭时，整个后端可正常启动，订单 GET/POST/指定决策 PUT 在通过安全过滤后返回 503 `ORDER_UNAVAILABLE`，不执行任何订单操作；显式开启时必须提供 A/B 接口及正式 `OrderNoticePort`、`OrderConversationPort` 适配器，否则启动失败。此开关不提供身份绕过能力。M04 专属异常映射处理 400/401/403/409；商品不存在 404 `ITEM_NOT_FOUND`、自购 403 `SELF_PURCHASE_FORBIDDEN` 暂待团队确认。

本地 `database/local-test/m04/` 的模拟 `user/item` 表、`X-M04-Test-User` 请求头和模拟适配器只用于隔离测试，均不在正式后端运行代码或正式 migrations 中。真实 MySQL 的仓储读写检查 17 项通过；使用模拟 A/B 依赖的 HTTP/MySQL 检查 26 项通过，含商品下架与下单争锁分支。两项检查后订单表为 0 行、模拟商品保持 `on_sale`。这**不是**正式 Session 登录或真实商品服务联调。

默认开关验证：不传 `m04.order.enabled` 时，用同样的 classpath 编译并运行 `StartupGateCheck.java`。预期健康检查为 200，订单 GET 为 503 `ORDER_UNAVAILABLE`；这个程序不提供模拟身份或商品适配器。

## 卖家接单与拒绝

`PUT /api/v1/orders/{id}/accept` 与 `/reject` 使用同一事务和锁顺序：先无锁定位订单的商品 ID，再经 B 接口锁商品行，最后锁订单行并重查。接单复核卖家、待确认状态、商品在售及预约时间；M04 更新本单，B 在同事务内标记商品已售，M04 批量将其他待确认单改为 `cancelled/system`。拒绝仅改变本单为 `rejected`。订单更新还带 `pending_confirm` 条件，防止并发状态变化被覆盖。

`OrderItemPort.markSold` 必须由 B 使用与 M04 相同的数据源和事务实现，失败时抛异常以使整个事务回滚。当前真实 A/B 适配器仍缺失，默认门禁保持关闭；本地检查只用 `database/local-test/m04/` 的模拟适配器。2026-12-12 在独立 MySQL 库通过 30 项接单/拒绝 HTTP 检查；并发两笔接单记录到不同 MySQL 连接，仅一笔成功；人为在商品更新后抛异常，订单与商品均回滚。检查程序清理本次数据。

## 普通取消与双方确认

`PUT /api/v1/orders/{id}/cancel` 仅供买卖参与者使用。待确认申请只改本单为 `cancelled` 并记录 `buyer/seller` 来源、服务端固定原因及北京时间 `cancelled_at`；待交易订单取消时，如果商品仍为 `sold`，经 B 的 `restoreOnSaleIfSold` 在同事务中恢复 `on_sale`，若为 `off_shelf` 则保持下架。此前 `cancelled/system` 的其他申请不会重新打开。

`OrderModuleCollaborationService.cancelByAdmin(orderId, reason)` 是供 E 调用的内部业务能力，仅允许 `pending_confirm` 和 `pending_trade`，不提供用户 REST 路由。待确认取消不改商品；待交易且商品为 `sold` 时要求 B/A 适配器实现 `OrderItemPort.handleAdminCancellation`，在同事务内校验商品违规状态和卖家账号状态，只能明确恢复 `on_sale` 或保持不可售。默认实现失败关闭，避免缺少正式契约时误恢复。E 必须先校验管理员身份并记录审计归属；具体校验人与审计字段待团队确认。状态更新成功后会在订单事务内同步向双方发送 `ADMIN_CANCELLED` 通知。

`PUT /api/v1/orders/{id}/complete` 只处理待交易订单。确认时间仅在本人字段为空时写入；双边时间存在后才条件更新为 `completed` 并记录 `completed_at`。重复确认不覆盖首次时间；当前暂按幂等 200 返回订单现状，具体响应语义待团队确认。取消与确认沿用先锁商品、后锁订单的顺序，保证并发操作串行检查；商品恢复失败会触发整个事务回滚。

2026-12-13 在独立 MySQL 库、测试专用 A/B 适配器下通过 48 项取消/确认 HTTP 检查，含并发及故障回滚。正式 Session 与 B 的商品恢复实现仍待联调；管理员取消尚未实现。72 小时任务的本地实现与验证见下节。

## 72 小时自动完成（本地已提交，待正式联调）

单实例调度器 `OrderAutoCompletionScheduler` 仅在 `m04.order.enabled=true` 时加载；默认每 60 秒唤醒、每批 100 条，分别可用 `m04.order.auto-complete.interval-ms`、`batch-size` 调整，首次延迟可用 `initial-delay-ms` 调整。查询只取 `pending_trade` 且 `appoint_time <= 服务端当前时间 - 72 小时`，利用 `(status, appoint_time, id)` 索引并按 `(appoint_time, id)` 游标分页。单条失败会记录原因并继续后续候选，下轮从头扫描以重试失败项。

`OrderAutoCompletionService.completeIfDue` 是独立 Spring Bean 的 `@Transactional` 方法；调度器经 Bean 代理逐笔调用，避免同类自调用使事务失效。每笔操作先锁商品、再锁订单，并复核状态与到期时间；条件更新只写 `status=completed` 和 `completed_at`，保留原买卖双方确认时间，不伪造确认。仅在条件更新成功后在同事务内向双方同步发送 `ORDER_AUTO_COMPLETED`；失败或重复扫描不通知。完成、取消、拒绝、待确认记录不会被补完成。任务记录名称、起止时间、扫描数、完成数、失败数及逐笔失败原因。该实现只处理订单，不实现 D 模块的七天默认评价。

2026-12-13 在独立 MySQL 库通过 16 项固定时间直接调用与真实调度器检查：72 小时边界、批量、失败重试、重复扫描、与人工确认/取消并发，以及重启补扫。直接调用的场景使用显式测试时间；另一次重新启动的应用由真正的 `@Scheduled` 线程触发补扫。正式 A/B 服务仍未接入，测试适配器只存在于 `database/local-test/m04/`。


## 一期接口与跨模块协作清单

| 用户 REST 接口 | 作用 | 当前边界 |
| --- | --- | --- |
| `POST /api/v1/orders` | 当前登录买家申请商品，返回订单 ID 和 `pending_confirm` | 请求只含 `itemId`、`appointTime`、`appointPlace`；身份从 A 的可信 Session 获取 |
| `GET /api/v1/orders?role=buyer|seller&page=1&pageSize=20` | 本人买家或卖家订单分页，返回 `items`、`total` | `pageSize` 上限 100；参数和返回字段待前端确认 |
| `GET /api/v1/orders/{id}` | 买卖双方读取订单详情 | 包含真实取消来源、原因、时间；历史空值仍为空 |
| `PUT /api/v1/orders/{id}/accept` | 卖家接单，商品转已售并系统关闭其他申请 | B 须在同一数据源事务内更新商品 |
| `PUT /api/v1/orders/{id}/reject` | 卖家拒绝本申请 | 不改变商品与其他申请 |
| `PUT /api/v1/orders/{id}/cancel` | 参与者取消申请或待交易订单 | 待交易商品恢复须经 B；已下架不恢复 |
| `PUT /api/v1/orders/{id}/complete` | 买卖双方分别确认，双确认后完成 | 重复确认暂按幂等 200，待团队确认 |

所有接口使用统一 `ApiResponse`。订单端口默认关闭并返回 503；正式启用须先提供 A 的 Session/账号状态适配器、B 的商品锁与状态适配器，并确认正式 `user`/`item`/`trade_order` 迁移、列名、ID 策略和统一事务管理器。测试请求头与模拟商品实现仅位于 `database/local-test/m04/`，不用于正式运行。

定时任务 `OrderAutoCompletionScheduler` 默认 60 秒扫描、每批 100 笔，仅自动完成预约时间已过 72 小时的 `pending_trade`；它不伪造双方确认时间，也不触发 D 的评价任务。16 项 MySQL 检查中，固定时间边界、重试、并发由直接调用 `runOnce` 验证；重启补扫由真实 `@Scheduled` 线程验证。

**B 下架协作（内部 Service，调用契约待 B 确认）：** B 是事务所有者，先在同一 MySQL 数据源中锁定商品行，完成商品 `off_shelf` 更新，然后在事务提交前调用 `OrderModuleCollaborationService.closePendingForOffShelf(itemId)`。M04 仅将该商品的 `pending_confirm` 批量改为 `cancelled/system`，返回受影响行数；待交易及终态不变。方法要求活动的可写事务，但无法在 M04 单独证明调用方已经持有商品锁，正式 B 适配时必须遵守前置条件。M04 不回调 B，避免循环调用；任一写入失败由 B 的事务整体回滚。

**D 订单事实（内部 Service）：** `findOrderFact(orderId)` 返回可选的订单 ID、商品 ID、状态、买卖双方 ID 与 `completedAt`；`findOrderFactForUpdate(orderId)` 返回相同事实并锁订单行，要求调用方已有同数据源的可写事务。D 据此自行判断评价资格与七天规则；M04 不实现评价逻辑。协作 Bean 随 `m04.order.enabled=true` 加载，锁顺序及正式适配器约定见 `docs/M04_INTEGRATION.md`。

**E 管理员介入（内部业务核心已提供，正式契约待冻结）：** `OrderModuleCollaborationService.cancelByAdmin(orderId, reason)` 仅在 M04 启用后加载，需由 E 在可信管理员权限校验后调用；它不接受管理员 ID，也不开放 REST。只允许 `pending_confirm`、`pending_trade`，原因限 1–200 字符，写入 `cancel_by=admin` 及取消元数据。E 负责管理员认证和审计归属，调用时序、审计字段和失败响应待确认。待交易商品恢复通过 `OrderItemPort.handleAdminCancellation` 由 B/A 组合适配器核验违规处置、卖家账号状态和商品状态；M02 适配器执行商品处置规则，卖家账号及违规状态决定是否恢复在售，事务须为 READ_COMMITTED。管理员取消后同步发送 `ADMIN_CANCELLED`。封禁批量处理已由 `AccountBanOrderService` 提供候选收集、锁定、复核和取消能力，M08 在同一事务内编排。

2026-12-13 在独立 MySQL 库通过 15 项 B/D 协作检查：下架仅关闭两笔待确认申请、保留待交易及终态、记录 `system` 来源、同事务回滚、重复调用、订单事实字段和不存在记录。该验证使用本地模拟依赖，不代表真实 B/D 联调。Vue 前端已在 `frontend/`，正式展示字段和错误码仍待团队确认。

## 前后端独立浏览器联调

2026-12-13 以真实 Vue 页面、Spring Boot HTTP 和独立 MySQL 测试库，加上仅位于 `database/local-test/m04/` 的模拟 A/B 依赖，验证了五条业务链路：买家申请→卖家接单→双方确认；卖家拒绝；买家取消待确认；接单后取消并恢复商品在售；同商品多申请接受一笔后系统取消其他申请。页面刷新持久化、分页、操作禁用、403/409 错误和过期页面 409 自动刷新也已检查。创建申请遇到 409 后列表未刷新的前端问题已修复。测试记录和运行步骤见 `database/local-test/m04/README.md`；组员集成要求见 `docs/M04_INTEGRATION.md`。这不代表正式 Session、CSRF、团队 A/B/D/E 或正式迁移联调成功。

联调或演示通过环境变量 M04_ORDER_ENABLED=true 或启动参数 --m04.order.enabled=true 显式启用。需确认 M01/M02/M05/M13 适配器和数据库迁移已就绪。默认关闭，公共配置由团队统一决定。未认证及缺失 CSRF 的请求仍由安全过滤器拒绝。

## MySQL 专项复现

要求 MySQL 8.0.16+（本次使用 8.0.45）、Java 17、Maven、PowerShell 7。仅用于本机独立测试。初始化引用仓库的 local-setup/00_schema_all.sql 草案结构，追加 M13 测试结构与分类种子。CD 仓储测试使用单独的标记夹具表。

在仓库根目录运行以下命令，密码由交互提示输入。

~~~powershell
$dir = 'database/local-test/m04-mysql-repro'
& "$dir/initialize.ps1" -MySqlBin 'C:/Program Files/MySQL/MySQL Server 8.0/bin'
& "$dir/run.ps1" -Worktree "$env:TEMP/campus-m04-repro" -Maven 'mvn'
& "$dir/initialize.ps1" -MySqlBin 'C:/Program Files/MySQL/MySQL Server 8.0/bin' -RevokeLockAccess
~~~

初始化需要本机管理员权限，目标库和账户必须不存在。运行脚本在独立 origin/ljy 工作树复制 C 的测试修复，并限定 A/C 测试数据库。C_BARRIER_MYSQL_* 指向 campus_market_c_barrier_repro2_test，AC_MYSQL_* 指向同库，CD_MYSQL_* 指向 campus_market_cd_repro2_test，三个 *_TEST 均显式启用。Maven 执行四个测试类，结果在独立工作树 backend/target/surefire-reports。

仅为专用测试账户授予两个 performance_schema 表的 SELECT 用于锁等待观测，测试后执行撤销命令。中途失败也须撤销。测试账户仅有两个专用库的增删改查权限。确认测试结束且没有其他使用者后，可由管理员删除这两个专用库及 campus_m04_repro2@localhost 账户。工作树含测试专用改动，先检查再清理。禁止对正式库执行本脚本。
