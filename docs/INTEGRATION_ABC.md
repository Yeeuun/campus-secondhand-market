# ABC 第一轮工程整合状态

`integration/abc` 以 A/C 第一轮集成为基线，包含 A/B 集成、B 的 V1.4 商品增量和 C 截至 `2c91a97` 的订单增量。本轮再合入 B 的 `9a9b50f`（`62e56ef` 业务修正及后续事务契约文档）。本记录是工程检查，不代表真实 MySQL 或浏览器业务验收。

## 公共工程

- `frontend/src/router/index.js` 直接挂载 `/items`、`/items/:id`、`/items/publish`、`/my/items`、`/my/favorites`、`/orders`、`/messages`、`/profiles/:id`，统一使用 A 的登录守卫。
- B 的五个真实页面位于 `frontend/src/views/items/`；C 的订单页面位于 `frontend/src/views/orders/`。商品详情的下单资格使用 A 的 `GET /api/v1/conversations/by-item/{itemId}/me`。查询失败时关闭前端下单入口，C 后端仍须在同一订单事务中重新验证会话。
- B 下单按钮进入 `/orders?itemId={id}`，由 C 的订单页面打开购买申请弹窗。聊天页保留 C 的 `CreateOrderDialog`，商品卡跳转 `/items/{itemId}`。
- B/C 请求复用 `frontend/src/api/m01/http.js` 的 Cookie、CSRF 和失效处理。共享上传默认只注册 A Controller，B Controller 仅在 `m02-standalone` profile 注册；`m02.dev-auth=false`。
- 当前 `package.json` 与 `package-lock.json` 的直接依赖版本一致。B 最新前端仍复用 ABC 公共骨架；本轮 `npm test` 23 项通过，`npm run build` 转换 1738 个模块并成功。
- 登录强制弹窗代码及自动化测试已合入 A 的 `zc`；人工浏览器验收尚未完成。
- 公共上传根目录与静态映射的进一步统一优化尚未完成；现有认证策略及唯一上传 Controller 保留，图片匿名访问仍受 M01 Security 保护。

## B 最新增量与适配状态（9a9b50f）

- B 的两个新提交已普通合并；相对 `a39f793` 实际仅修改 B 的 `ItemService` 和三份 M02/M03 文档。唯一冲突为 `docs/M02_M03_INTEGRATION.md`，已保留 A 的实时会话/账号说明并合入 B 新增的封禁契约与失败语义。
- `M01AccountStatusAdapter`（`com.campusmarket.integration.ab`）实现 B 的 `AccountStatusPort.isActive(Long userId)`，由 Spring `@Component` 注册并委托 M01 `UserDirectoryService.find(long)`。active 返回 `true`；banned、不存在及无效 ID 返回 `false`；数据访问异常向上抛出。5 项定向测试通过。B 的 `ItemService` 在正式集成模式对缺失适配器或查询异常 fail-closed，`m02-standalone` 保留隔离降级。
- B 的 `ItemTradePort.restoreOnSaleIfSold(Long)` 返回 `ItemTradePort.RestoreOutcome`：`RESTORED_ON_SALE` 或 `KEPT_UNAVAILABLE`；账号状态无法确认时正式模式抛 `DEPENDENCY_UNAVAILABLE`。C 当前 `OrderItemPort.restoreOnSaleIfSold(long)` 仍是 `void`，两端不能直接赋值/实现兼容；由 C 与 B 确认适配器如何将返回结果映射给订单流程，本轮未新增适配器。
- B 的 `PendingTradeQueryPort.findPendingTradeItemIds(long sellerId): List<Long>` 与 C `OrderModuleCollaborationService.findPendingTradeItemIds(long)` 方法形状相符，但当前没有把 C 服务接到 B 端口的适配 Bean。B 最新正式模式在该查询缺失或失败时抛 503，避免不完整封禁处置；只有 `m02-standalone` 才降级为仅处理在售商品。正式封禁联动因此仍需 C 提供适配并由 E 编排验收。
- B 的 `AccountStatusPort` 接口注释仍描述“未提供实现时按账号有效处理”，与 ABC 正式模式实际 fail-closed 逻辑不一致；应由 B 更新接口注释/独立模式说明，避免使用者误读。本轮未改 B 业务文件。
- B 文档新增封禁预锁建议（候选商品和订单先锁、再锁用户）。该方案尚未由 A/B/C/E 共同审查或确认，本轮仅归档为 B 提议，不视作 ABC 已冻结的全局事务/锁契约。

## C 的后续维护范围

C 负责 `backend/src/main/java/com/campusmarket/m04order/` 中的正式 `OrderItemPort`、`OrderConversationPort` 适配及订单业务测试；负责新的正式 `trade_order` 迁移草案、`docs/M04_INTEGRATION.md` 和订单页面 `frontend/src/views/orders/`、`frontend/src/components/orders/`、`frontend/src/api/orders.js`。正式通知适配器已有 `M05OrderNoticeAdapter`，仍需真实事务联调。公共 `App.vue`、路由、认证 Axios、Vite、上传入口、依赖清单由 A 统一整合，涉及改动先协商。

C 已在 `OrderModuleCollaborationService.findPendingTradeItemIds(long sellerId): List<Long>` 提供只读候选查询，仅返回该卖家 `pending_trade` 订单对应的去重商品 ID，按 ID 升序。C 的隔离库测试记录为 12 项检查；ABC 本轮未运行该数据库测试。查询不持有最终处置锁，B 须根据锁内真实商品状态下架，E 负责编排和审计；正式封禁联调仍未完成。

## 迁移草案与锁

| 归属 | 实际文件 | 表或变更 |
|---|---|---|
| A | `V001__m01_auth.sql`、`V002__m05_messages.sql` | `user`、验证码、`conversation`、`message` |
| A | `V003__m01_bio.sql`、`V004__m05_system_notice.sql`、`V005__m01_m05_timestamps.sql` | 简介、系统通知、时间戳增量 |
| B | `V006__m02_m03_item.sql` | `item`、`item_image`、`favorite` |
| C | `database/local-test/m04/02_trade_order.sql` | 仅本地测试草案；正式迁移待 C 提供 |

上述 V001–V006 仍在 `drafts/`，不代表团队正式编号。不得在 ABC 联调库执行 C 的 `01_mock_dependencies.sql`，它会创建模拟 `user`、`item`。A 的时间字段为 `DATETIME(6)`，B/C 当前草案主要用 `DATETIME`，正式迁移需统一精度与外键策略。本轮不执行 SQL。

聊天普通发送及内部通知按商品→用户（ID 升序）→会话→消息取得锁；订单操作按商品→订单→通知中的用户、会话、消息；B 下架先锁商品再调用下游。E 若持有用户行锁后再锁商品，可能与聊天商品→用户形成循环等待。封禁和批量取消的全局锁顺序待 A/B/C/E 共同确认，不在本轮调整。

## 仍待验收

2026-12-14 本轮 Maven `-DskipTests compile` 以 Java 17 release 编译 171 个源文件成功；`M01AccountStatusAdapterTest` 5 项通过、0 失败/错误/跳过。前端测试 23 项通过，生产构建转换 1738 个模块成功。M05 订单通知适配器本轮未重跑。仍需完成登录弹窗人工浏览器验收、真实订单通知/状态联调、上传配置优化、独立数据库及真实浏览器业务联调；不得将上述内容标为已验收。旧压缩包不在当前树，经 B 确认允许保留其既有历史对象；C 已同意保留既有邮箱元数据和旧本机路径历史，本分支不重写共享历史。
