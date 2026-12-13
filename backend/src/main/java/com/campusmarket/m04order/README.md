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
- `OrderParticipantRules` 限制订单查看、普通取消和完成确认由买卖双方执行，接单与拒绝仅由卖家执行；缺失身份和无关用户分别报错。管理员专用取消暂未实现。

规则不代替 Session 身份获取、商品状态、双方确认时间、数据库事务等业务校验。参数错误、缺失身份、越权和状态冲突的异常，待 HTTP 层分别映射到 400、401、403、409。

验证记录：后端 Maven 按 Java 17 目标编译成功；独立临时 Java 程序检查状态规则 27 项、预约和参与者规则 30 项，均通过。当前团队 POM 未引入测试框架，因此临时验证程序未加入仓库。

新增跨模块方法、字段和状态前，由相关模块负责人先确认 `docs/INTEGRATION.md`。模块不得直接修改其他模块的数据表。

## 基础订单接口（待 A/B 联调）

`POST /api/v1/orders` 创建 `pending_confirm` 申请；`GET /api/v1/orders` 按当前用户的 buyer/seller 身份分页查询。M04 只维护 `trade_order`，通过 `OrderIdentityPort` 获取可信身份和账号状态，通过 `OrderItemPort` 在同一数据源事务中锁定商品并复核状态；正式实现须由 A/B 模块提供。当前没有 A/B 正式实现。

订单 Service 和 Controller 由 M04 专属 `m04.order.enabled=true` 条件开关加载。默认关闭时，整个后端可正常启动，订单 GET/POST 仅返回 503 `ORDER_UNAVAILABLE`，不执行任何订单操作；显式开启时仍必须提供 A/B 接口实现，否则启动失败。此开关不提供身份绕过能力。M04 专属异常映射处理 400/401/403/409；商品不存在 404 `ITEM_NOT_FOUND`、自购 403 `SELF_PURCHASE_FORBIDDEN` 暂待团队确认。

本地 `database/local-test/m04/` 的模拟 `user/item` 表、`X-M04-Test-User` 请求头和模拟适配器只用于隔离测试，均不在正式后端运行代码或正式 migrations 中。真实 MySQL 的仓储读写检查 17 项通过；使用模拟 A/B 依赖的 HTTP/MySQL 检查 26 项通过，含商品下架与下单争锁分支。两项检查后订单表为 0 行、模拟商品保持 `on_sale`。这**不是**正式 Session 登录或真实商品服务联调。

默认开关验证：不传 `m04.order.enabled` 时，用同样的 classpath 编译并运行 `StartupGateCheck.java`。预期健康检查为 200，订单 GET 为 503 `ORDER_UNAVAILABLE`；这个程序不提供模拟身份或商品适配器。

## 卖家接单与拒绝

`PUT /api/v1/orders/{id}/accept` 与 `/reject` 使用同一事务和锁顺序：先无锁定位订单的商品 ID，再经 B 接口锁商品行，最后锁订单行并重查。接单复核卖家、待确认状态、商品在售及预约时间；M04 更新本单，B 在同事务内标记商品已售，M04 批量将其他待确认单改为 `cancelled/system`。拒绝仅改变本单为 `rejected`。订单更新还带 `pending_confirm` 条件，防止并发状态变化被覆盖。

`OrderItemPort.markSold` 必须由 B 使用与 M04 相同的数据源和事务实现，失败时抛异常以使整个事务回滚。当前真实 A/B 适配器仍缺失，默认门禁保持关闭；本地检查只用 `database/local-test/m04/` 的模拟适配器。2026-12-12 在独立 MySQL 库通过 30 项接单/拒绝 HTTP 检查；并发两笔接单记录到不同 MySQL 连接，仅一笔成功；人为在商品更新后抛异常，订单与商品均回滚。检查程序清理本次数据。

## 普通取消与双方确认

`PUT /api/v1/orders/{id}/cancel` 仅供买卖参与者使用。待确认申请只改本单为 `cancelled` 并记录 `buyer/seller` 来源；待交易订单取消时，如果商品仍为 `sold`，经 B 的 `restoreOnSaleIfSold` 在同事务中恢复 `on_sale`，若为 `off_shelf` 则保持下架。此前 `cancelled/system` 的其他申请不会重新打开。

`PUT /api/v1/orders/{id}/complete` 只处理待交易订单。确认时间仅在本人字段为空时写入；双边时间存在后才条件更新为 `completed` 并记录 `completed_at`。重复确认不覆盖首次时间；当前暂按幂等 200 返回订单现状，具体响应语义待团队确认。取消与确认沿用先锁商品、后锁订单的顺序，保证并发操作串行检查；商品恢复失败会触发整个事务回滚。

2026-12-13 在独立 MySQL 库、测试专用 A/B 适配器下通过 48 项取消/确认 HTTP 检查，含并发及故障回滚。正式 Session 与 B 的商品恢复实现仍待联调；管理员取消尚未实现。72 小时任务的本地实现与验证见下节。

## 72 小时自动完成（本地开发，尚未提交）

单实例调度器 `OrderAutoCompletionScheduler` 仅在 `m04.order.enabled=true` 时加载；默认每 60 秒唤醒、每批 100 条，分别可用 `m04.order.auto-complete.interval-ms`、`batch-size` 调整，首次延迟可用 `initial-delay-ms` 调整。查询只取 `pending_trade` 且 `appoint_time <= 服务端当前时间 - 72 小时`，利用 `(status, appoint_time, id)` 索引并按 `(appoint_time, id)` 游标分页。单条失败会记录原因并继续后续候选，下轮从头扫描以重试失败项。

`OrderAutoCompletionService.completeIfDue` 是独立 Spring Bean 的 `@Transactional` 方法；调度器经 Bean 代理逐笔调用，避免同类自调用使事务失效。每笔操作先锁商品、再锁订单，并复核状态与到期时间；条件更新只写 `status=completed` 和 `completed_at`，保留原买卖双方确认时间，不伪造确认。完成、取消、拒绝、待确认记录不会被补完成。任务记录名称、起止时间、扫描数、完成数、失败数及逐笔失败原因。该实现只处理订单，不实现 D 模块的七天默认评价。

2026-12-13 在独立 MySQL 库通过 16 项固定时间直接调用与真实调度器检查：72 小时边界、批量、失败重试、重复扫描、与人工确认/取消并发，以及重启补扫。直接调用的场景使用显式测试时间；另一次重新启动的应用由真正的 `@Scheduled` 线程触发补扫。正式 A/B 服务仍未接入，测试适配器只存在于 `database/local-test/m04/`。
