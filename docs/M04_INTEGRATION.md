# M04 下单与线下交易集成说明

本说明对应 `ymz` 分支。M04 只读写 `trade_order`；身份、商品、评价和管理员流程通过各模块 Service 契约协作。后端为 Java 17、Spring Boot、Spring JDBC/JdbcTemplate、MySQL；前端为 Vue 3、Vite、JavaScript、Vue Router、Axios、Element Plus。没有 MyBatis-Plus、Pinia 或 TypeScript。

> **阶段验收进度（2026-12-14）：** 本地隔离环境已完成真实 A/B/C 后端三轮联调及补测，并完成 Selenium/Edge 代表性浏览器验收。验收范围、证据边界、未覆盖项和跨模块待办见 [M04_ACCEPTANCE.md](M04_ACCEPTANCE.md)。这不表示生产验收、正式迁移批准或压力测试完成。本文后续早期章节保留各阶段当时的记录；其中“尚待真实联调”等结论应按记录时点理解，本次验收范围以阶段验收文档为准。

## 用户 REST API

以下接口路径均相对于统一前缀 `/api/v1`，实际请求地址需在表格路径前添加该前缀。响应统一包裹为 `{code,message,data}`。操作人必须由服务端可信 Session 确定；请求体不接收可信 `userId`。

| 方法与路径 | 请求或参数 | 成功结果及规则 |
| --- | --- | --- |
| `POST /orders` | `{itemId,appointTime,appointPlace}` | 201，`{orderId,status:"pending_confirm"}`；商品在售、不可自购、预约时间须晚于当前时间，地点不超过 100 字符；同买家同商品仅允许一笔待确认申请，重复返回 409 `ORDER_DUPLICATE_PENDING` |
| `GET /orders/{id}` | 无请求体 | 200，参与者详情含快照、预约、创建/接单/确认/完成/更新时间及取消来源；无关用户 403，不存在 404 |
| `GET /orders` | `role=buyer\|seller&page=1&pageSize=20` | 200，`{items,total}`；仅查本人，`pageSize` 为 1–100 |
| `PUT /orders/{id}/accept` | 无请求体 | 卖家接单，订单转 `pending_trade`，商品转已售，其他待确认申请转 `cancelled/system` |
| `PUT /orders/{id}/reject` | 无请求体 | 卖家拒绝，订单转 `rejected` |
| `PUT /orders/{id}/cancel` | 无请求体 | 买卖参与者取消待确认或待交易订单；后者按商品状态恢复在售 |
| `PUT /orders/{id}/complete` | 无请求体 | 买卖双方分别确认；双确认后为 `completed`，重复确认目前幂等返回现状 |

`OrderSummary` 包含 `orderId,itemId,itemTitleSnapshot,itemPriceSnapshot,itemCoverSnapshot,buyerId,sellerId,status,appointTime,appointPlace,buyerConfirmedAt,sellerConfirmedAt`；快照取自 B 锁定商品时的真实标题、BigDecimal 价格与封面，前端不能指定。状态字符串为 `pending_confirm`、`pending_trade`、`completed`、`rejected`、`cancelled`。交易对象资料、取消来源和完成时间不在列表 DTO 中；详情接口返回已记录的时间和取消来源，不返回未记录的拒绝时间、取消时间或原因。典型错误：400 `INVALID_INPUT`、401 `SESSION_EXPIRED`、403 `FORBIDDEN`/`SELF_PURCHASE_FORBIDDEN`、404 `ITEM_NOT_FOUND`/`ORDER_NOT_FOUND`、409 `ORDER_STATE_CONFLICT`。部分错误码待团队冻结。

## 模块接入条件

- **A 身份与账号**：`M01OrderIdentityAdapter` 已将 `OrderIdentityPort.currentUserId()` 和 `requireActiveAccount(userId)` 接到服务端 Session 与实时账号状态；订单前端 `src/api/orders.js` 复用 `src/api/m01/http.js`，由 A 的客户端统一携带 Cookie 与 `X-CSRF-TOKEN`。正式代码不得解析 `X-M04-Test-User` 或 `m04TestUser`。
- **A 会话（V1.4 下单前置）**：ABC 第一阶段新增 `M05OrderConversationAdapter`，在 `m04.order.enabled=true` 时将 `OrderConversationPort.hasConversation(long itemId, long buyerId, long sellerId)` 直接委托给 A 的 `ConversationEligibilityService.hasPriorConversation`；适配器不创建会话或消息、不捕获异常，也不另启事务。商品和账号校验、预约复核及重复申请检查之后，写订单和发送 `ORDER_CREATED` 之前执行此校验；不存在时返回 409 `ORDER_CONVERSATION_REQUIRED`。只要求已建立会话，不要求已发普通消息或卖家回复。缺少正式 Bean 时显式启用 M04 必须启动失败，不能使用测试适配器。
- **会话查询的事务与锁风险**：静态检查显示 M04 创建先锁商品，再执行重复申请的订单锁；M05 会话资格服务本身没有事务注解，调用 B 的 `ItemMessagingQuery.find` 普通读取商品和图片，再用普通 `COUNT` 读取会话，不使用 `FOR UPDATE`。M02 当前适配器的 `find` 使用普通 SELECT；同数据源和事务管理器时这些读取参与调用方事务，但 MySQL 的隔离级别及已有一致性读快照可能使查询看不到并发新提交的会话或看到较早的商品版本，具体行为须实测，不能把商品行锁当作会话行锁。正式联调前 A/B/C 须确认共用数据源和事务管理器、会话建立/删除语义、读一致性、商品→订单→后续通知锁顺序，并验证并发、死锁和通知失败回滚；本阶段未真实启用订单模块或连接数据库。
- ABC 第一阶段定向验证：`M05OrderConversationAdapterTest` 3 项、既有 `M05OrderNoticeAdapterTest` 2 项通过，覆盖原样传参、真假结果、异常传播及订单模块开关装配；Maven 编译通过。这些检查不代表真实事务或业务联调通过。
- V1.4 阶段验证：隔离会话 HTTP/MySQL 检查 23 项、订单快照和重复申请回归 28 项通过；2026-12-13 按 `ymz` 锁文件执行 `npm ci` 后，前端测试 4 项和生产构建通过，实际 Vite 版本为 8.4.2。隔离测试使用内存会话记录，不能证明正式 A 会话或 Session/CSRF 联调通过。
- **B 商品**：`M02OrderItemAdapter` 在 `m04.order.enabled=true` 时委托 B 的 `ItemTradePort`，映射锁定商品的 ID、卖家、状态、标题、价格和封面；商品不存在保持 null。缺少标题、价格或封面时新订单创建失败，不伪造快照；历史订单的锁定及状态操作不因商品封面缺失被此校验拦截。接单委托 `markSold`；普通及管理员取消委托 B 的 `restoreOnSaleIfSold`，B 的 `RESTORED_ON_SALE` / `KEPT_UNAVAILABLE` 均是有效结果，管理员取消映射为 M04 同名处置结果，空结果或异常不静默放行。B 负责审核、管理员下架与卖家账号策略，A 的 `M01AccountStatusAdapter` 负责正式账号状态读取；M04 不直接访问其他模块表。B 的 `BizException` 在 M04 Controller 保留原状态、错误码和消息，包括依赖不可用 503 与商品状态冲突 409。
- **B/C 双向协作**：`M02OrderCollaborationAdapter` 仅在 M04 启用时提供 B 的 `PendingTradeQueryPort`、`OrderClosePort`、`OrderQueryPort`，通过 `ObjectProvider` 延迟取得 M04 协作服务，避免 B 商品服务与 M04 商品适配器在构造期循环依赖。候选商品查询原样委托；B 下架关闭待确认申请沿用 B 原可写事务，并同步通知实际关闭订单的买家；商品详情关联查询只返回商品和用户是否存在买家或卖家订单的布尔事实，详情可见性仍由 B 判断。M04 关闭时无这些 Bean，不能视作已成功关闭订单或完成封禁处置；B 的可选依赖在不同调用路径存在降级行为，正式联调必须确认启用及失败策略。
- 上述适配器不声明独立事务；B/M04/M05 须共用 DataSource 和事务管理器，调用路径须遵守商品→订单→用户→会话→消息及多行锁排序。B 恢复策略使用普通读取账号状态，和并发封禁的时序、隔离级别、真实锁顺序及回滚须联合验收；本次未执行迁移或连接正式/共享数据库。
- 2026-12-14 定向验证：`M02OrderAdaptersTest` 9 项、会话适配器 3 项及通知适配器 2 项通过，覆盖映射、缺失快照、恢复结果、异常 HTTP 映射、双向端口及真实 B 服务的 Spring 装配；下架关单测试验证可写事务门禁和通知异常传播，但不代表真实数据库回滚已验收。
- **D 评价与举报**：`OrderModuleCollaborationService.findOrderFact(orderId)` 为普通事实读取；`findOrderFactForUpdate(orderId)` 返回 `Optional<OrderFact>`，其中包含 `orderId,itemId,status,buyerId,sellerId,completedAt`，无订单时为空，ID 非正数时抛出 `IllegalArgumentException`。后者只读事实并通过现有仓储执行订单行 `SELECT ... FOR UPDATE`，调用方必须先开启可写事务，与 M04 共用 DataSource 和事务管理器；无事务或只读事务时失败，不创建独立事务，锁持续至调用方事务结束。D 的 `OrderPort.lock` 正式适配器应调用后者，映射 `status.getValue()` 和上述字段至 D 的 `Domain.Order`，空结果映射为 D 的 `ORDER_NOT_FOUND`；不要在持有订单锁后再获取商品锁，须与其他模块共同核对锁顺序和死锁重试。评价资格、七天规则、举报校验及到期未评价扫描由 D 负责，M04 不重复实现。
- D 指定版本的到期扫描使用 `status='completed'`、`completed_at<=cutoff` 和 `id>afterId`，按 ID 升序检查双方是否缺评价。M04 **隔离测试表**已有 `(status,completed_at,id)` 索引，支持状态及完成时间范围筛选，但范围列之后的 ID 不能保证满足全局 ID 排序；查询计划也可能选择主键扫描。正式迁移尚未确定，需结合实际数据量、review 索引及 MySQL `EXPLAIN` 验证，不能据此认定正式库已有该索引或扫描性能已验收。
- 2026-12-13 在本机隔离库 `campus_market_m04_dev` 使用真实 MySQL 和 Spring JDBC 事务执行 `OrderFactMySqlLockCheck`：14 项检查通过。首个可写事务调用锁定事实查询后，独立连接更新同一订单被阻塞；首个事务分别提交或回滚后，更新均可继续。无事务及只读事务调用被拒绝，订单状态及业务时间未改变；测试订单按 ID 删除并复核。未启动服务，也未接入真实 D 适配器；正式联调仍需验证同数据源、事务管理器、锁顺序与并发行为。
- **E 管理员介入**：M04 提供内部 `OrderModuleCollaborationService.cancelByAdmin(orderId, reason)`，无管理员 REST。仅允许 `pending_confirm`/`pending_trade`；待确认不改商品，待交易按上述 B/A 端口结果恢复或保持不可售。E 必须负责管理员权限校验和审计归属。正式调用方、权限证明、审计字段、违规商品处置和错误语义须由 E/A/B/C 冻结；封禁批量取消仍未实现。
- **B/E 卖家封禁候选**：`List<Long> findPendingTradeItemIds(long sellerId)` 为内部只读查询，只返回指定卖家 `pending_trade` 订单的商品 ID，去重并按 ID 升序；无结果返回空列表，非正卖家 ID 抛出 `IllegalArgumentException`。结果仅用于筛选候选，不持有用于最终处置的行锁，查询后商品和订单状态可能改变；正式封禁流程必须在统一事务中遵守既有商品→订单锁顺序，并在锁内重新校验商品及订单状态。该方法不实施封禁、商品下架或批量取消。隔离表现有 `(seller_id,created_at,id)` 只能利用卖家前缀筛选，不能覆盖状态过滤和商品排序；正式迁移建议评估 `(seller_id,status,item_id)` 联合索引，结合真实数据量和 `EXPLAIN` 决定，尚未修改任何结构或确认正式库索引。
- 2026-12-13，`PendingTradeItemsCheck` 在本机 M04 隔离库完成 12 项检查，覆盖不同卖家、五种状态、空结果、去重、排序与非法 ID；测试数据在事务中回滚并复核。该检查不代表 B/E 正式封禁流程已联调。

## M05 订单通知

M04 定义 `OrderNoticePort.sendOrderNotice(OrderNoticeCommand)`，返回 `long conversationId`；Command 字段顺序与 A 在 `origin/zc` 提交 `e4b795e420ee4fb8206ab9137c9057ead9a6af68` 的正式契约一致：`orderId,itemId,buyerId,sellerId,recipientId,eventType`。M04 自有 `OrderNoticeEventType` 与 A 的事件枚举同名兼容，但 M04 不依赖或复制 M05 存储实现。生产适配器应将端口字段映射到 `OrderNoticeService.sendOrderNotice(OrderNoticeCommand)`。

| M04 已成功的事务节点 | 事件 | 收件人 |
| --- | --- | --- |
| 创建订单 | `ORDER_CREATED` | 卖家 |
| 卖家接单 | `ORDER_ACCEPTED` | 买家 |
| 卖家拒绝 | `ORDER_REJECTED` | 买家 |
| 参与者取消待确认/待交易 | `BUYER_CANCELLED` / `SELLER_CANCELLED` | 对方 |
| 接单关闭其他待确认申请 | `OTHER_REQUEST_CLOSED` | 各实际被关闭申请的买家 |
| B 下架关闭待确认申请 | `ITEM_OFF_SHELF_CLOSED` | 各实际被关闭申请的买家 |
| 首方确认且订单仍待交易 | `ORDER_PARTY_CONFIRMED` | 另一方 |
| 第二方确认并完成 | `ORDER_COMPLETED` | 买卖双方各一条，不额外发送单方确认 |
| 72 小时自动完成 | `ORDER_AUTO_COMPLETED` | 买卖双方各一条 |
| E 授权调用内部管理员取消 | `ADMIN_CANCELLED` | 买卖双方各一条 |

`ACCOUNT_BANNED_CANCELLED` 仅保留事件名，封禁批量取消未实现。通知只在条件更新实际成功后同步调用；重复确认、终态/无效操作、扫描重试和未变更的批量候选不产生通知。批量关闭先在商品锁已持有的前提下按订单 ID 锁定候选行，再逐条带状态条件更新，通知收件人来自成功更新的记录。

M04 写服务在 `m04.order.enabled=true` 时要求存在 `OrderNoticePort` Bean；缺适配器会导致启动失败，没有生产空实现或静默丢弃路径。ABC 已保留 `M05OrderNoticeAdapter`，它在 M04 原订单事务内同步调用 M05；双方需使用同一 DataSource/事务管理器，M05 `MANDATORY` 接入，不得异步、`REQUIRES_NEW` 或提交后回调；异常必须传播以回滚订单、商品及通知写入。A 当前通知说明的锁顺序为商品→按 ID 用户→会话→消息；M04 持商品→订单锁后才进入通知端口，未发现 A 通知回调 M04 的已知反向路径，但账号处置和聊天并发仍可能延长持锁时间或形成数据库等待/死锁。联调需确认商品锁一致、用户锁排序一致、无通知回调订单、统一事务管理器，并通过并发压测和死锁重试策略验收。

`m04.order.enabled` 默认关闭。只有正式 A/B 适配器、共用事务、正式数据库迁移、Session/CSRF 方案均到位后才可开启；显式开启而缺少端口实现时启动失败。关闭时订单列表、创建及详情 GET 返回 503 `ORDER_UNAVAILABLE`；PUT 的 503 兜底尚未统一。前端 503 提示为“订单服务尚未接入，请稍后再试”。72 小时自动完成仅处理到期 `pending_trade`，不伪造双方确认时间；单实例调度、批量和间隔设置见模块 README。

## 数据库与时间

`database/migrations/drafts/V007__m04_trade_order.sql` 是新建表的**未冻结草案**，版本号、执行方案和结构须由团队确认；本轮仅静态核对，未连接 MySQL 或执行 SQL。其前置是已核实并按团队最终版本顺序部署 A 的 user、B 的 item（当前对应 V001、V006；V002–V005 及后续依赖按团队迁移计划执行）。若已有 `trade_order`，不得直接运行该建表草案：须先盘点现有表、编号和历史数据，单独设计备份、升级、校验及回滚方案。正式联调库**禁止执行** `database/local-test/m04/01_mock_dependencies.sql`，它会创建模拟 user/item；本地 `02_trade_order.sql` 及增量工具也不可作为正式迁移。

字段静态核对：19 列与 `TradeOrder`、`TradeOrderJdbcSchema` 的 INSERT/SELECT/UPDATE 及 `TradeOrderRowMapper` 对齐。`id` 和三个关联 ID 为有符号 BIGINT；快照为标题 VARCHAR(40)、价格 DECIMAL(10,2)、封面 VARCHAR(255)，均非空；状态 VARCHAR(20) 限定五态；预约时间和地点非空，地点 VARCHAR(100)。`agreed_at`、买卖双方确认时间、`completed_at`、`cancelled_at` 可空；`cancel_by VARCHAR(16)`、`cancel_reason VARCHAR(200)` 可空且不伪造历史值。`created_at`、`updated_at` 非空，由数据库默认生成，后者更新时自动维护。订单 ID 暂拟 AUTO_INCREMENT；非空快照历史数据、无封面策略和实际字段约束仍待确认。脚本没有待确认订单的唯一约束：重复申请由商品行锁与事务内查询控制，允许历史订单及多个买家的申请。

索引均为候选，最终须按正式数据量和 MySQL `EXPLAIN` 评审：

| 索引 | 对应查询 |
| --- | --- |
| `(buyer_id, created_at, id)`、`(seller_id, created_at, id)` | 双方分页按 `created_at DESC, id DESC` 及计数；MySQL 可考虑反向扫描 |
| `(item_id, status, id)` | 同商品待确认订单按 ID 升序锁定和批量关闭 |
| `(item_id, buyer_id, status)` | 同买家同商品待确认申请检查；与上一项列序不同，不互为左前缀 |
| `(status, appoint_time, id)` | 72 小时到期扫描的状态、时间范围和时间/ID 游标 |
| `(status, completed_at, id)` | D 的完成状态和完成时间范围筛选；D 按 ID 排序，范围列之后的 ID 不保证满足全局排序 |
| `(seller_id, status, item_id)` | B/E 卖家待交易商品去重和升序候选查询 |

A 的 V001 `user.id`、B 的 V006 `item.id` 草案都是有符号 BIGINT 主键，均为 InnoDB/utf8mb4；V007 使用相同类型和引擎字符集。草案暂列三条物理外键，均为 `ON DELETE RESTRICT ON UPDATE RESTRICT`，禁止级联删除历史订单；B 的 V006 跨模块引用采用逻辑外键，因此物理外键是否采用、历史脏引用处理、硬删除和归档策略仍须团队冻结。索引依赖、目标 MySQL 版本及 CHECK 约束行为也须验证。

所有订单时间列拟用 `DATETIME(6)`，业务值是 Asia/Shanghai 墙上时间；`DATETIME` 本身不保存时区。M04 使用 `LocalDateTime`、`Timestamp.valueOf` 和 `getObject(..., LocalDateTime.class)`，静态上可映射微秒；`CURRENT_TIMESTAMP(6)` 依赖 MySQL 会话时区，必须与应用/JDBC、数据库服务器和浏览器约定统一。A 当前草案为微秒，B 的 V006 商品时间仍是 `DATETIME` 秒精度。Java 可能产生纳秒，入库会受 MySQL/JDBC 精度处理影响，必须实测截断或舍入及往返结果；预约严格晚于当前时间，自动完成条件是预约时间 `<= now - 72h`，需覆盖微秒及跨精度边界，不能因静态类型匹配认定真实边界已验证。

## 前端接入

`frontend/src/api/orders.js` 封装七个用户接口，`http.js` 处理统一响应、Cookie 和预留 CSRF 头；`src/views/orders/OrdersView.vue` 管理角色、分页及操作，`src/components/orders` 为订单卡片、申请弹窗和 `OrderDetailDialog.vue` 详情弹窗。详情取消区只展示真实 `cancelBy`、`cancelReason`、`cancelledAt`；字段为空时不补造历史节点。`src/utils` 为状态文案、错误文案和仅开发演示数据；`src/router`、`src/layouts`、`src/styles` 为公共骨架。依赖和启动命令见 `frontend/README.md`。默认 Vite 配置只代理 `/api`、`/uploads` 到本机 8080，未注入测试身份。开发服务器有明确标记的内存演示模式；生产构建默认真实接口且无演示入口。

ABC 第四阶段：B 商品详情先调用会话资格接口，符合条件后跳转 `/orders?itemId=...`；订单页接受正十进制安全整数并自动打开对应申请弹窗，关闭或成功后移除 `itemId` 并保留其余查询参数和 hash，非法或缺失参数只显示列表。商品 ID 改变时重建弹窗以清空旧表单；成功后切换到买家首页并刷新，409 保留准确提示并刷新列表。聊天页仍使用原有弹窗 props 和事件。基于测试专用 API mock 的 Vue 组件检查已覆盖入口、关闭、切换、成功、会话和重复申请 409；前端测试 25 项及 Vite 7.3.8 生产构建通过。真实 Session/CSRF、商品资格、聊天跳转和订单写入仍需浏览器及正式模块联调，本次未连接数据库。

B 商品详情页拿到真实商品 ID 后可引入：

```vue
<CreateOrderDialog v-model="createOpen" :item-id="item.id" @created="refreshOrders" @conflict="refreshOrders" />
```

提交成功或 409 后刷新相应数据；409 会保留表单并显示冲突提示。商品入口正式路由及 A/B 展示字段仍须团队约定。

## 隔离验证与剩余边界

`database/local-test/m04/README.md` 给出编译、测试启动、Vite 测试代理、身份切换及清理步骤。2026-12-13 以真实 Vue 页面、真实 HTTP 和真实 MySQL `campus_market_m04_dev`，配合**测试专用模拟 A/B**，验证五条链路：申请→接单→双方确认；卖家拒绝；买家取消待确认；接单后取消并恢复在售；同商品接受一笔后系统取消其他申请。还检查了刷新持久化、分页、提交时禁用、真实 403/409 和过期页面 409 自动刷新。申请弹窗的 409 列表刷新缺口已修复。

同日完成订单详情浏览器联调：买家和卖家页面均能打开真实订单详情，页面中的商品快照、预约地点、创建和接单时间与 MySQL 一致；两张卖家页面先后操作同一待确认订单，旧页面再次接单收到 409 后，订单列表与已打开详情均刷新为 `pending_trade`，显示真实接单时间及双方未确认。默认关闭时新增详情路径也经 HTTP 检查返回 503 `ORDER_UNAVAILABLE`。本轮测试创建的订单 116 和临时商品 301–305 已按准确 ID 清理，复核后订单表为空、商品 100 保持 `on_sale`。前端锁文件及安装版本为 Vite 8.4.2。

V1.3 取消信息及管理员业务核心定向验证：JdbcTemplate 仓储映射 18 项、取消/确认 HTTP 与 MySQL 51 项、B/D/E 内部协作和管理员取消 30 项、订单快照与详情 HTTP 28 项通过；覆盖买家/卖家/系统/下架取消元数据、重复取消不覆盖、管理员两种可取消状态、终态拒绝、商品合规可恢复/卖家不允许恢复/商品违规/已下架保持不可售、同事务故障回滚。详情对话框在开发演示模式下实测展示新取消的来源、原因和时间；种子中的空历史值不显示虚构原因或时间。`npm test` 4 项通过，Vite 8.4.2 `npm run build` 与 Maven 编译通过。隔离库升级前订单数为 0，仅增量添加两列可空字段；升级后测试均清理完毕，订单仍为 0，商品 100 为 `on_sale`。

2026-12-13 V1.3 通知触发定向验证：真实 Spring Boot HTTP + 本机独立 MySQL `campus_market_m04_dev`，使用只存在于 `database/local-test/m04` 的身份/商品/事务通知测试适配器。订单生命周期取消/确认 61 项、接单/拒绝及并发 34 项、B/D/E 协作（含下架批量关闭及管理员取消）35 项、固定时间自动完成/重试/重启 23 项通过。验证通知事件、实际收件人、双方完成通知、重复确认/重扫无重复，以及通知写入后注入异常时订单、商品和通知记录整体回滚。发现并修复待交易重复确认再次通知另一方的问题。测试后只读复核订单行 0、测试通知记录 0、商品 100 为 `on_sale`；临时商品由各测试程序清理。

截至上述隔离测试记录时点，这些检查不代表正式 Session、CSRF、团队 A/B/D/E/M05 模块或正式迁移联调成功；当时的隔离检查使用本地测试适配器。彼时 ABC 的真实事务链路尚待验证。D 的评价、E 的管理员权限/审计归属及团队正式迁移仍待接入和确认；管理员取消当前只有受限的内部 Service，没有 REST 入口。

## 最新阶段验收进度（2026-12-14）

- **本地 ABC 后端：** 已完成本文件所列真实 HTTP/MySQL 联调范围，包含基础交易、会话前置、拒绝/取消、下架/重新上架、访问控制、有限并发、72 小时自动完成、通知和事务回滚。第三轮独立 Session 及 HTTP 503 故障补测结果见 [M04_ACCEPTANCE.md](M04_ACCEPTANCE.md)。并发样本是受控竞态，不是压力测试。
- **浏览器页面：** 已使用 Selenium 4.44/Edge 通过正常验证码登录，检查商品咨询门禁、下单跳转和弹窗、校验/关闭/切换、买入/卖出列表、五态展示、代表性订单创建/重复申请提示/取消、订单详情及既有聊天通知。订单 23 专属会话通知未确认；触发来源限流后停止读取。
- **待协调事项：** `/api/v1/categories` HTTP 500 属于 M02 分类接口；多个测试商品共用 HTTP 200 且成功解码的 32×32 测试图片，导致封面呈纯色。这两项未在本次修复，也不列作 M04 已通过或已修复。
- **环境与证据：** 测试库为隔离库 `campus_market_abc_ymz`，不代表生产环境。原始 HTTP 记录、浏览器脚本和截图位于 Git 忽略目录 `backend/target`，不属于已提交文件。验收期间未执行迁移、未直接修改数据库、未提交或推送。

M04 普通订单业务已完成本地 A/B/C 联调；D 评价与举报模块的正式适配，以及 E 管理员权限、审计和封禁联合处置仍属于后续跨模块工作，不纳入本阶段 M04 普通交易闭环验收。

后续正式迁移和生产验收仍须责任团队另行确认。

## C/D 评价协作锁顺序与完成订单扫描（2026-12-14）

- C 提供 `OrderModuleCollaborationService.findOrderFactForUpdate(orderId)`，在调用方已有的可写事务中锁定并读取订单事实；D 负责评价资格、评价记录及自动补评业务，七天评价期限只由 D 判断，M04 不实现该规则。
- D 的 `ReviewService.submit`、`eligibility`、`fillOverdue` 通过 C 的订单事实锁定能力获取 M04 订单行锁。取得订单锁后，D 及后续调用链不得再获取商品行锁，也不得间接调用会获取商品锁的业务接口；之后只访问 D 的评价数据，以及普通读取 `upload_record` 检查图片归属，不增加商品锁。
- C/D 必须使用同一个 `DataSource`、事务管理器和事务，使订单行锁持续到调用方事务提交或回滚。若未来引入多数据源，须重新验证事务传播、锁持有范围及回滚行为后才能启用协作。
- C 提供只读内部查询 `findCompletedBefore(cutoff, afterId, limit)`，作为 D 自动评价扫描的候选查询。候选条件为 `status=completed`、`completed_at IS NOT NULL`、`completed_at <= cutoff`、`id > afterId`，按 ID 升序并受 limit 限制；查询不锁定或修改订单，也不产生通知。D 对每个候选重新锁定订单并复核完成状态、时间及双方评价记录，再执行幂等补评。
- D 的自动评价调度器继续默认关闭；完成隔离真实 MySQL 查询/事务验证、依赖确认及数据库迁移正式确认前，不得启用调度。
- V007 草案现有索引 `(status, completed_at, id)` 可用于状态等值与完成时间范围筛选；因 `completed_at` 为范围列，后续 `id` 未必能同时满足全局 `ORDER BY id`。本次最小 MySQL 夹具的两个游标执行计划均使用该索引，`type=range`、预估 `rows=4`，Extra 包含 `Using where; Using index; Using filesort`。这是小样本计划，后续仍须以代表性数据量验证扫描和排序成本，再决定是否调整索引；本次未修改 V007，未执行项目迁移。
- 真实 MySQL 候选扫描已通过：`CompletedOrderMySqlTest` 使用独立 `campus_market_cd_test` 库的最小表和独立账号，通过实际 C 仓储验证 cutoff 前/等于/后一微秒、完成时间为空、其他四种状态、ID 游标、多页升序不重不漏、limit 1/1000 及非法边界、空结果，并对比查询前后的全部订单与通知哨兵行。该测试不启动完整业务上下文，不代表真实 M05 通知链路或 C/D 评价事务联合验收。数据使用唯一测试标记并全部事务回滚，结束后订单与通知表均为 0 行；ABC 联调库所有表的测试前后校验和一致。测试库结构保留，未执行 V008/V009。Maven 本轮定向测试共 24 项通过；原始计划、报告与加密连接配置位于 Git 忽略的 `backend/target/cd-*`，不属于已提交证据。自动评价调度器继续关闭。
- 第一阶段收尾后仍待完成：完整评价提交事务的真实 MySQL 联合验证、代表性数据量下的 EXPLAIN 与 filesort 性能评估、V008/V009 正式迁移及评价图片业务验收，以及自动评价调度器启用前的专项验证；本阶段提交不代表全部 C/D 业务验收完成。


## 最终集成状态（2026-12-17）

基线 `8812e74a18a68ad1a80457311e5940086f997ee5` 已集成 ABCD 及当时的 E 编排。ABC 普通订单、C/D 评价和举报入口、C/E 管理员取消与封禁编排已完成相应范围验证。7 组真实 MySQL C/E 服务层验收通过，详见 [M04_ACCEPTANCE.md](M04_ACCEPTANCE.md) 和 [复现资产](acceptance/m04-ce/README.md)。未完成全系统压力或 C/E HTTP 端到端验收。

- A 提供同事务账号锁及锁内 status、role，M05 使用已存在的合法会话。B 提供商品预锁、静默下架和恢复策略。D 负责评价资格及七天规则，C 仅提供订单事实和候选扫描。
- E 单笔取消及封禁编排须使用可写 READ_COMMITTED 事务。封禁先收集候选，再依次按 ID 预锁商品、订单、用户，复核范围，更新账号、静默下架及取消订单、恢复符合条件的商品，最后批量通知并写审计。
- 范围冲突须回滚整笔事务后重新收集，最多尝试三次。缺失会话返回 409 CONVERSATION_REQUIRED，整笔回滚且不自动重试或补建。通知和审计失败须回滚全部数据库变更。
- C/D 取得订单锁后不得再获取商品锁。各模块须共用 DataSource 与事务管理器。跨商品处置须全范围预锁，不循环调用单商品关单。B 的旧 forceOffShelfBySeller 暂无外部调用方。
- V007 等迁移的正式编号、约束及部署顺序仍需团队确认。D 五项需求边界、代表性数据性能和压力验证仍待处理。
