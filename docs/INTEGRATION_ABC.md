# ABC 第一轮工程整合状态

`integration/abc` 以 A/C 第一轮集成为基线，包含 A/B 集成、B 的 V1.4 商品增量和 C 截至 `2c91a97` 的订单增量。本轮再合入 B 的 `9a9b50f`（`62e56ef` 业务修正及后续事务契约文档）。本记录是工程检查，不代表真实 MySQL 或浏览器业务验收。

## 公共工程

- `frontend/src/router/index.js` 直接挂载 `/items`、`/items/:id`、`/items/publish`、`/my/items`、`/my/favorites`、`/orders`、`/messages`、`/profiles/:id`，统一使用 A 的登录守卫。
- B 的五个真实页面位于 `frontend/src/views/items/`；C 的订单页面位于 `frontend/src/views/orders/`。商品详情的下单资格使用 A 的 `GET /api/v1/conversations/by-item/{itemId}/me`。查询失败时关闭前端下单入口，C 后端仍须在同一订单事务中重新验证会话。
- B 下单按钮进入 `/orders?itemId={id}`，由 C 的订单页面打开购买申请弹窗。聊天页保留 C 的 `CreateOrderDialog`，商品卡跳转 `/items/{itemId}`。
- B/C 请求复用 `frontend/src/api/m01/http.js` 的 Cookie、CSRF 和失效处理。共享上传默认只注册 A Controller，B Controller 仅在 `m02-standalone` profile 注册；`m02.dev-auth=false`。
- 当前 `package.json` 与 `package-lock.json` 的直接依赖版本一致。B 最新前端仍复用 ABC 公共骨架；本轮 `npm test` 23 项通过，`npm run build` 转换 1738 个模块并成功。
- 登录强制弹窗代码及自动化测试已合入 A 的 `zc`；人工浏览器验收尚未完成。
- 公共上传已统一使用 `UploadRoot`，由唯一 `UploadWebConfig` 映射 `/uploads/**`；A/B 写入与读取共享同一根目录。M01 认证、CSRF 和头像业务限制保留，图片访问仍受 M01 Security 保护。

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
| B | `V017__m02_m03_item.sql`、`V018__m03_keyword_subscription.sql` | `item`、`item_image`、`favorite`、`keyword_subscription` |
| C | `database/migrations/drafts/V007__m04_trade_order.sql` | 正式迁移草案；尚未执行、正式编号仍待全组确认 |
| C | `database/local-test/m04/02_trade_order.sql` | 旧本地测试脚本；不应用于本次 ABC 初始化 |

上述 V001–V007 仍为草案，不代表团队正式编号。不得在 ABC 联调库执行 C 的 `01_mock_dependencies.sql`，它会创建模拟 `user`、`item`。A 的时间字段为 `DATETIME(6)`，B/C 当前草案主要用 `DATETIME`，正式迁移需统一精度与外键策略。本轮不执行 SQL。

聊天普通发送及内部通知按商品→用户（ID 升序）→会话→消息取得锁；订单操作按商品→订单→通知中的用户、会话、消息；B 下架先锁商品再调用下游。E 若持有用户行锁后再锁商品，可能与聊天商品→用户形成循环等待。封禁和批量取消的全局锁顺序待 A/B/C/E 共同确认，不在本轮调整。

## 仍待验收

2026-12-14 早前集成检查：Maven 编译、`M01AccountStatusAdapterTest` 5 项、前端测试 23 项及构建均通过。登录弹窗人工浏览器验收及真实订单联调当时未完成。

## C 正式适配器增量（`c29208d`）

- `upstream/integration/m04-adapter` 与 ABC 的共同祖先为 `c3d9a2f`；本次 14 个文件增量均保留，无删除项。普通合并提交为 `4de11c9`。
- 已合入 M02 商品交易适配、M02 协作查询适配、M05 会话适配、订单服务和 Repository 调整、V007 迁移草案、订单页面入口调整及配套测试/文档。原有 `M01AccountStatusAdapter`、共享 `UploadRoot` 和统一上传配置继续保留。
- V007 仅作为草案合入，**没有执行 SQL**。真实数据库事务行为、订单状态联动及真实 A/B/C 业务联调由相应模块负责人后续完成；本轮的适配器单元/上下文测试不代表真实数据库验收。
- 本轮 Maven `-DskipTests compile` 成功，以 Java 17 release 编译 174 个源文件。M04 定向测试 `M02OrderAdaptersTest`（9 项）、`M05OrderConversationAdapterTest`（3 项）、`M05OrderNoticeAdapterTest`（2 项）共 14 项全部通过，失败/错误/跳过均为 0。首次无 agent 测试启动遇 Windows Attach pipe 权限错误并停滞；预加载本地 Byte Buddy agent 后同一测试组成功。
- 前端 `npm test`：27 项通过、0 失败；`npm run build`：Vite 转换 1738 个模块并成功。

仍待完成：真实 MySQL 迁移及事务验收、真实订单通知/状态联调、A/B/C 跨模块浏览器业务联调。上述事项未在本轮宣称通过。历史压缩包、既有邮箱元数据及旧路径按此前成员确认保留；本轮未重写历史。

## M01 强制登录弹窗人工验收

用户已确认以下浏览器验收全部通过：强制登录弹窗及防绕过、验证码登录、登录后回跳、页面刷新后的 Session 恢复、头像上传与显示、退出登录，以及登录主按钮 hover 渐变修复。该个人验收使用 H2 和 Mock 邮件环境，不代表真实 MySQL 全站联调或 SMTP 验收。

本次修复后前端自动化测试 27 项通过、0 失败；Vite 生产构建成功（1738 个模块）。登录主按钮的通用 hover 覆盖已排除，专用 hover 使用轻微加深渐变；样式修复提交为 `a32a6b3`。

## D 正式交付工程合并（`83452eb`）

- D 的 `upstream/lzy` 与原 ABC `e0eab05` 的共同祖先为 `e0eab05`，已普通合并，保留 A/B/C 的业务文件、登录守卫、请求封装及路由；新增评价与举报页面路由，均要求登录。
- `V008__m06_m07_review_report.sql`、`V009__shared_upload_record.sql` 仍为 `database/migrations/drafts/` 下的迁移草案，正式编号待团队确认。本轮未对 MySQL 执行 SQL；真实数据库迁移与业务验收由 D 及相关负责人完成。
- Maven `-DskipTests compile` 成功，202 个源文件按 Java 17 release 编译。`ABCDIntegrationTest` 在隔离 H2 中 6 项通过，`DemoProfileStartupTest` 1 项通过，失败、错误、跳过均为 0。首次沙箱运行的上传用例因目录权限返回 503；在正常文件权限下复验全部通过。
- 前端 `npm test` 27 项通过、0 失败；`npm run build` 成功，转换 1743 个模块。以上为工程验证，不代表真实 MySQL 或浏览器跨模块业务验收通过。

## A 封禁协作接口交付（`cda04bc`、`f788bae`）

- `com.campusmarket.m01auth.service.UserDirectoryService.lockAll(Collection<Long> ids): List<UserDirectoryService.User>`：调用方须已有可写事务；按用户 ID 去重、升序取得用户行锁并返回最新状态。缺失账号与数据库异常明确失败。E 外层处置完成前保持同一事务；`AccountStatusService.setBanned(long, boolean)` 沿用已取得的用户锁，提交后才使 Session 失效。
- `com.campusmarket.m05message.service.OrderNoticeService.sendOrderNotices(List<OrderNoticeCommand> commands): List<Long>`：调用方须在同一可写事务中预锁相关商品、订单、账号并核验订单事实。A 先校验整批命令及已有会话，再按会话 ID 升序加锁、按事件键去重并写入。缺失会话返回 `409 CONVERSATION_REQUIRED`，批量入口不会补建会话；单笔通知接口维持原行为。任一失败须使调用方事务回滚。
- 两次提交仅改 A 的 M01/M05、定向测试和协作说明。合并后 Maven 编译成功；`AccountPrelockTest` 4 项及 `M05IntegrationTest` 27 项共 31 项通过，失败、错误、跳过均为 0。测试使用隔离 H2，**真实 MySQL 并发预锁与批量事务联调尚未执行**。
- SRS V1.5 的重复封禁、补充处置审计、有限次并发重试及失败 409 提示由 M08 外层业务编排负责；本次未实现或验收这些规则。

## M01 锁内角色读取补充（`ffcb440`）

`UserDirectoryService.User` 内部 DTO 新增 `role()`，取值为数据库账号行中的 `user` 或 `admin`。`lockAll(Collection<Long>)` 的签名、可写事务前置条件、ID 去重与升序加锁行为不变；E 可在同一事务持锁期间读取角色并决定自己的封禁规则。角色不进入会话对方信息或公开主页的 HTTP 响应。未改动 B/C/D/E 业务、数据库结构或 M05 通知语义。

本次 Maven 编译成功。已完成的定向测试中，`AccountPrelockTest` 4 项、`M01AccountStatusAdapterTest` 5 项、`ConversationEligibilityControllerTest` 4 项及 `M05IntegrationTest` 27 项通过。`M01IntegrationTest` 的 18 项中 2 项因旧 H2 夹具未提供集成后 B/D 依赖而返回 503；`IdentityIntegrationTest` 的 8 项中 2 项公开主页测试遇到同类夹具问题，均未记为通过。后续需单独修订隔离夹具并复验；真实 MySQL 并发锁内角色读取未执行。
