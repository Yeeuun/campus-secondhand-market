# ABC 第一轮工程整合状态

本地 `integration/abc` 以 A/C 第一轮集成为基线，合入 A/B 集成、B 的 V1.4 商品增量和 C 截至 `2c91a97` 的订单增量。本记录是工程检查，不代表真实 MySQL 或浏览器业务验收。

## 公共工程

- `frontend/src/router/index.js` 直接挂载 `/items`、`/items/:id`、`/items/publish`、`/my/items`、`/my/favorites`、`/orders`、`/messages`、`/profiles/:id`，统一使用 A 的登录守卫。
- B 的五个真实页面位于 `frontend/src/views/items/`；C 的订单页面位于 `frontend/src/views/orders/`。商品详情的下单资格使用 A 的 `GET /api/v1/conversations/by-item/{itemId}/me`。查询失败时关闭前端下单入口，C 后端仍须在同一订单事务中重新验证会话。
- B 下单按钮进入 `/orders?itemId={id}`，由 C 的订单页面打开购买申请弹窗。聊天页保留 C 的 `CreateOrderDialog`，商品卡跳转 `/items/{itemId}`。
- B/C 请求复用 `frontend/src/api/m01/http.js` 的 Cookie、CSRF 和失效处理。共享上传默认只注册 A Controller，B Controller 仅在 `m02-standalone` profile 注册；`m02.dev-auth=false`。
- 当前 `package.json` 与 `package-lock.json` 的直接依赖版本一致。2026-12-13 在本机运行前端测试 21 项通过、Vite 生产构建成功；另以 `--sourcemap` 构建，产物的 sources 明确包含 B 的五个页面、C 的 `OrdersView` 与 `CreateOrderDialog`、A 的 `MessagesView`。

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

2026-12-13 本轮 Maven 以 Java 17 release 编译 168 个源文件成功；前端测试 21 项通过、生产构建成功。已有 Surefire 报告显示 `M05OrderNoticeAdapterTest` 2 项通过、0 失败，但该报告早于 C 的 `2c91a97` 合并，本轮未重跑此类。仍需 C 的正式适配与迁移、独立数据库及真实浏览器业务联调。旧压缩包不在当前树，经 B 确认允许保留其既有历史对象；C 已同意保留既有邮箱元数据和旧本机路径历史，本分支不重写共享历史。
