# E/C 单笔管理员取消订单

依据 YMZ 确认的契约实现，C 基线为 integration/m04-adapter 的 c29208d。本次 E 改动保存在 feature/e-admin，联合编译依赖该 C 基线及其 A/B 实现。封禁批量关单及全局预锁方案不在本次范围内。

## E 管理端入口

新增 POST /api/v1/admin/orders/{id}/cancel，请求体为 {"reason":"管理员取消理由"}。这是本次选择的 E HTTP 路由，C 的内部入口仍为 OrderModuleCollaborationService.cancelByAdmin(long, String)，未新增 C 管理员 REST。

请求沿用 M01 Session 和 X-CSRF-TOKEN，必须为 active 管理员。E 拦截器校验权限，OrderAdminService 在业务入口再次从服务端身份取得操作者 ID。客户端 actorId 不作为审计依据。

理由按 trim 后 1–200 字符校验，订单 ID 必须为正数。成功返回统一 ApiResponse，其中 data 为 {"orderId":1,"status":"cancelled"}。

E OrderAdminService 开启 REQUIRED 事务，调用 C 的代理服务，然后写 audit_log。审计 target_type=order、target_id=订单 ID、action=ORDER_CANCELLED，理由使用同一份规范化内容。审计失败必须回滚订单、商品和通知。E 不写 trade_order、item 或消息表。

商品恢复由 C 的正式 M02OrderItemAdapter 委托 B 的 restoreOnSaleIfSold，E 未重复实现恢复策略。取消来源 admin 和 ADMIN_CANCELLED 双方通知仍由 C 生成。

## HTTP 错误

| 情况 | 状态 | code |
|---|---|---|
| 非法 ID、缺失或非法理由、无效 JSON | 400 | INVALID_INPUT |
| 未登录 | 401 | SESSION_EXPIRED |
| 无管理员权限或账号已封禁 | 403 | M01 对应 code |
| 订单不存在 | 404 | ORDER_NOT_FOUND |
| 终态订单、重复取消、订单或商品状态冲突 | 409 | ORDER_STATE_CONFLICT |
| M04 未启用或商品依赖不可用 | 503 | DEPENDENCY_UNAVAILABLE |
| 其他未预期依赖异常 | 500 | 由全局异常处理器处理，业务层不吞异常 |

OrderAdminExceptionHandler 仅作用于 E 的 OrderAdminController，并明确优先级，避免 C 的 OrderController 专用异常映射无法覆盖 E 入口。其他 B BizException 保留 B 原状态与 code，ITEM_STATE_CONFLICT 在该入口归一为 ORDER_STATE_CONFLICT。

## 初始隔离验证

在本仓库 .image-diagnosis/m04-e-validation/source 中展开 C 的 c29208d，并覆盖 E 的 m08admin 主代码和新增测试，再使用 C 的 pom.xml 联合编译。没有修改正在运行的 8080 后端，也没有合并 C 分支或执行 MySQL 迁移。

新增 OrderAdminIntegrationTest 使用真实 E/C Service、C 的 M02OrderItemAdapter、C 的订单 JDBC 仓储和 Spring 事务，在隔离 H2 中验证提交及回滚。身份服务、B 商品策略和 M05 通知端口为测试替身，替身写入同一事务的测试表，不能据此声称已经完成真实 A/B/C/E 的 MySQL 和浏览器联调。

覆盖待确认取消、待交易恢复/保持不可售、已完成/已拒绝/已取消冲突、重复请求、理由边界、404/400/401/403/409/503/500 映射、服务关闭、可信审计 ID、双收件人通知，以及第二条通知失败和审计失败时回滚订单/商品/通知/审计。

本次结果为 E 新增 16 项测试通过、C 的 M02OrderAdaptersTest 9 项通过，E 前端构建通过。额外运行 M01IntegrationTest 的 17 项时有两项失败：avatarUploadOwnershipAndStaticRead 期待 400 实际 201，patchWhitelistAndPublicPrivacy 期待 200 实际 503。已在单独展开且未加入任何 E 代码的 c29208d 基线重复运行，复现相同的两项失败。因此联合测试总计 42 项、40 项通过、2 项基线失败，不能表述为全量测试通过。这两项未在本次修改范围内修复。

前端 httpAdminApi.cancelOrder(id, reason) 已接入共享 Session/CSRF 请求逻辑，审计动作增加中文显示。当前未增加独立订单处置页面，也未将尚未接入的举报处置流程冒充真实订单取消。

后续真实联调需在统一 ABC/E 后端配置启用 M04 和正式适配器，补齐经团队确认的订单及商品迁移、测试数据，然后验证真实 Session/CSRF、B 商品恢复、M05 消息和审计在同一 MySQL 事务中提交及失败回滚。

## 后续修复及真实 MySQL 结果

上述两项 M01 失败已排查并修复。上传测试按已接入的商品上传契约更新，新增集成层 UnifiedUploadExceptionHandler 保留 B 的无效图片等业务异常语义。公开主页测试补齐 B 商品表和实际商品夹具，并检查 AVAILABLE 商品卡片及隐私过滤。继承自 C 的测试与测试表修复保存在 docs/m01-ab-test-fixes.patch，可应用于 c29208d；新增异常处理器位于本仓库 backend/src/main/java/com/campusmarket/integration/ab。

最终定向回归 42 项全部通过。扩大到 M01 全部匹配测试及 E/C 测试后，共 92 项，其中 66 项执行通过、26 项按原有环境条件跳过，无失败或错误。

真实 MySQL 联调已完成，使用单独的 campus_market_ce_1214 库及 8081 后端，123 项 HTTP/数据库断言全部通过，使用实际 A/B/C/E 服务、B 商品恢复及 M05 通知适配器。验证报告、复现方式和剩余范围见 docs/M08_MYSQL_INTEGRATION_RESULTS.md。原 8080 服务及 campus_market 库未改动。
