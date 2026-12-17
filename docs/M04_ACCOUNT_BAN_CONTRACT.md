# M04 封禁订单处置内部契约（第一阶段）

以下是 C 已实现的内部接口，位于 `AccountBanOrderService`，仅在 `m04.order.enabled=true` 时注册：

```java
List<BanOrderCandidate> collectBanOrderCandidates(long userId);
LockedScope lockBanOrders(long userId, Collection<BanOrderCandidate> candidates, Collection<Long> itemIds);
List<BanOrderCandidate> verifyBanScope(long userId, LockedScope token, Collection<Long> userIds);
BanCancellationResult cancelForAccountBan(long userId, LockedScope token, String reason);

record BanOrderCandidate(long orderId, long itemId, long buyerId, long sellerId, OrderStatus status) {}
record CancelledOrder(long orderId, long itemId, long buyerId, long sellerId,
                      OrderStatus previousStatus, LocalDateTime cancelledAt) {}
record BanCancellationResult(List<CancelledOrder> cancelledOrders, List<Long> sellerPendingTradeItemIds) {}
final class LockedScope { private LockedScope(); }
```

E 先收集候选，再在外层 `READ_COMMITTED` 可写事务内依次由 B 预锁商品、C 调用 `lockBanOrders` 按订单 ID 升序锁订单、A 预锁用户、C 调用 `verifyBanScope` 全量复核活动订单，最后调用 `cancelForAccountBan`。后三个 C 方法必须使用同一个已存在的可写事务；候选查询本身不加锁。B、A 分别保证商品和用户预锁；传入 ID 仅表示业务范围，不是锁的证明。E 负责事务和调用顺序，不得跨事务复用令牌。

令牌由 C 私有构造并绑定事务资源，支持事务挂起和恢复；事务结束、保存点回滚、复核失败或取消开始后失效。取消前必须复核。保存点回滚后须回滚整个外层处置事务，不能重新使用令牌。

复核发现新增活动订单或商品、参与者超出范围、锁内事实不一致时抛 `BanScopeConflictException`；无效参数抛 `IllegalArgumentException`，缺少可写事务或令牌无效抛 `IllegalStateException`。条件更新失败也抛范围冲突。异常必须传播到 E 的外层事务并使其整体回滚；调用方不得捕获后继续提交。

C 只静默取消 `pending_confirm`/`pending_trade`，来源为 `system`，不修改商品、不发送通知、不写审计。买家 `pending_confirm` 不影响商品状态；买家待交易商品恢复由 B 决定。结果中的卖家待交易商品 ID 来自取消前 C 已锁订单的最新状态，供 B 后续处置；C 不恢复这些商品。后续通知仅根据实际成功取消的订单生成。

## 验证和待冻结事项

隔离 H2 测试覆盖候选、锁内终态、范围冲突、令牌跨事务、保存点回滚、静默取消和失败回滚。2026-12-15 使用独立 `campus_market_cd_test` 扩展测试表及最小权限账号运行真实 MySQL 定向测试：覆盖买卖双方身份、锁定前活动状态变化与终态、升序结果、独立连接提交新候选后 READ_COMMITTED 范围冲突、中途条件更新失败整体回滚、取消来源/原因/时间、卖家待交易商品范围及令牌重复使用拒绝；数据按唯一标记清理并复核表为空。中途失败使用仓储故障注入，其余订单读写使用真实 MySQL。该表为专用测试结构，非正式迁移。ABC 联调库测试前后表校验和一致。

候选 SQL 的小样本 EXPLAIN 选择 `PRIMARY`、`type=index`、预估 3 行、`Using where`；候选索引包含买家及卖家索引。数据量过小，不能推断实际性能，仍需代表性数据验证。测试日志、执行计划保存在 Git 忽略目录 `backend/target/ban-*`。

真实 MySQL 联合封禁尚未验收。A/B/E 的预锁协议、账号提交屏障、通知顺序及整体并发行为仍须共同冻结并验证；`READ_COMMITTED` 范围复核本身无法阻止复核后的新订单。

2026-12-15 创建订单接入账号提交屏障：锁商品、执行重复申请锁定查询后，通过 A `lockAll` 锁定买卖双方并依据锁内状态拒绝非 active 账号，再校验会话、插单和发送通知。账号锁持有至事务结束；E 获取相关用户锁后仍须重新复核活动订单范围，覆盖其候选收集后、取得用户锁前已提交的订单。单笔通知重入已持有的商品和用户行锁。独立事务模拟的屏障验收见下文，完整联合封禁仍待 E/B 接入。

普通接单使用显式 `READ_COMMITTED` 事务：先锁商品，收集目标及同商品待确认订单 ID，再逐笔按 ID 升序锁定；按用户 ID 去重预锁卖家、目标买家和其他被关闭订单的买家，仅要求卖家及目标买家 active。完成接单、售出和其他申请关闭后，通过 M05 批量发送通知。M05 要求每个订单对应的合法会话已存在；新订单创建有咨询前置，但历史订单缺失会话时批量通知返回冲突并回滚整个接单，不回退单笔通知。接单若加入外层事务，外层必须显式声明 `READ_COMMITTED`，否则失败关闭。隔离测试不代表真实 MySQL 联合封禁并发验收。

## 其他普通订单写路径的锁约束

拒绝、取消和双方确认先锁商品及订单，再预锁双方账号，仅要求主动操作人 active。系统自动完成和管理员单笔取消预锁双方账号，不要求被处置人 active。单笔通知重入已持有的商品和账号锁，双方通知使用同一订单会话。取消涉及商品恢复时，B 在已锁商品及卖家账号后按最新事实决定是否恢复。管理员取消已售商品的外层事务须显式使用 `READ_COMMITTED`，否则 C 拒绝恢复，避免 B 的普通查询读到旧快照。E 需核对外层隔离配置。

B 持有商品锁后调用 `closePendingForOffShelf`。C 使用当前锁定读获取该商品待确认订单，按 ID 处理，预锁全部参与者且不要求 active，完成条件取消后批量发送通知。锁定读的物理扫描及间隙锁仍取决于 MySQL 执行计划与隔离级别，需真实并发验证。历史订单缺少合法会话时批量通知会失败并回滚。

B 已确认 `forceOffShelfBySeller` 当前没有外部调用方，现阶段保留原实现。未来跨商品批量处置不得循环调用单商品关单，应由 B/E 编排全范围预锁及静默处置，随后发送通知。逐商品获取锁可能在持有用户、会话或消息锁后再锁下一商品。完整 MySQL 联合封禁并发仍待 E/B 接入后验证。

## A/C 已确认的历史会话契约

M05 没有删除会话的业务接口或逻辑。正常先聊后买的会话不会因商品售出、下架、账号封禁或订单取消而消失。历史订单或测试数据缺少合法会话属于数据一致性异常。批量通知返回 HTTP 409 `CONVERSATION_REQUIRED`，整体业务事务回滚。该错误不属于瞬时并发冲突，不进入自动重试。C/E 不直接操作会话表，不自动补建会话，不回退逐笔通知。A 负责发布 `UserDirectoryService.User` 的 role 字段更新，C 不修改该 DTO，`lockAll` 签名、事务和锁顺序保持不变；M05 批量接口保持不变。

## 2026-12-15 独立 MySQL 集中验收

全局顺序为商品 → 订单 → 用户 → 会话 → 消息，同类行按 ID 升序预锁。创建、接单、拒绝、取消、双方确认和自动完成使用显式 READ_COMMITTED。创建、接单及自动完成加入外层事务时要求外层显式声明 READ_COMMITTED。接单和普通单商品下架通过 M05 批量通知，缺失会话时整体回滚。

- MySQL 8.0.45，独立库 `campus_market_c_barrier_test`，仅执行 V001—V007，保留草案中的外键、索引、类型和约束。服务器默认 REPEATABLE_READ，测试覆盖显式 READ_COMMITTED。未执行 V008/V009，未启动应用服务。
- `CBarrierMySqlTest` 使用 Spring 事务代理、真实 JDBC、M01 账号目录及写入、B 的 ItemService/商品适配器、M05 会话查询和通知适配器。E 外层事务由测试代码模拟，含 B 商品预锁、A 用户预锁和 C 范围复核。故障注入仅在测试消息仓储第二次写入前抛异常，第一次写入实际执行。测试直接插入或清理夹具会话以模拟历史异常。
- 最终 19 项真实 MySQL 测试及 27 项相关测试通过，失败、错误、跳过均为 0。覆盖买卖双方创建屏障的两种先后顺序、接单与封禁两种顺序、锁内账号复核、目标及其他买家封禁、接单锁顺序与通知、拒绝、双方取消及恢复、双方确认、72 小时自动完成、管理员取消、单商品下架及通知回滚、缺失会话冲突回滚。
- 并发使用锁持有事务、同步门闩及有限等待，并通过 `performance_schema.data_lock_waits` 观察用户和商品主键记录锁等待。创建先提交时复核发现新增候选并抛范围冲突。管理员已售商品恢复在外层 REPEATABLE_READ 下被拒绝，在显式 READ_COMMITTED 下按卖家最新状态处置。E 的外层事务仍须显式使用 READ_COMMITTED。
- 首轮并发探针发现默认隔离级别下独立创建订单发生 1213。InnoDB 记录显示 `idx_m04_buyer_created_id` 的 supremum 间隙锁与插入意向锁竞争。另一次独立自动完成探针发现 `uq_message_event_key` 的间隙锁与消息插入竞争。C 将创建和自动完成事务显式设为 READ_COMMITTED，并拒绝加入未显式声明该隔离级别的外层事务。修复后对应探针通过。
- EXPLAIN 中商品、订单和用户主键锁使用 PRIMARY；重复申请查询的小样本计划选择 `idx_m04_buyer_created_id`，下架关单选择 `idx_m04_item_status_id`。外键检查和二级索引仍可能引入额外锁。单商品下架的双事务测试在两种隔离级别下本次均完成，无死锁；建议 B/E 明确外层 READ_COMMITTED，并验证跨商品顺序。有限次通过无法排除其他数据分布下的死锁。
- 日志及计划位于 Git 忽略的 `backend/target/c-barrier-*`。测试数据已清理，ABC 联调库 8 张表的前后校验和一致。独立库保留空结构供复验，凭据仅在本机安全保存。
- 复验需设置 `C_BARRIER_MYSQL_TEST=true`、`C_BARRIER_MYSQL_URL`、`C_BARRIER_MYSQL_USER`、`C_BARRIER_MYSQL_PASSWORD`。锁等待观测还需临时授予测试账号对 `performance_schema.data_locks` 和 `data_lock_waits` 的 SELECT 权限，本次已在验收后撤销。
- C 单模块集中验收通过。ABC 已合入 A 的 `UserDirectoryService.User.role()`，取值为 `user` 或 `admin`。E 可使用 `lockAll` 返回的锁内 role 信息判断管理员封禁限制，具体权限规则由 E 负责。B 跨商品预锁及 E 外层事务协议、真实联合封禁与代表性数据压力验收仍需协作完成。


## 2026-12-17 C/E 联合验收结论

基线 `8812e74a18a68ad1a80457311e5940086f997ee5`，真实 MySQL 8.0.45、正式 A/B/C/E/M05 服务及 Spring 事务，7 组通过。覆盖管理员取消待交易订单、买家及卖家封禁、创建与封禁交错、接单与封禁交错、缺失会话及审计失败回滚。核对订单来源、商品、账号、双方通知及审计。锁等待观测为用户和商品 PRIMARY 记录锁。范围扩展后两笔订单均被处置，未观察到死锁和超时。

E 的 OrderAdminService 和 UserBanService 使用 READ_COMMITTED。保持商品 → 订单 → 用户 → 会话 → 消息顺序，同类行按 ID 升序。复核冲突仅在原事务回滚后重收候选，最多三次。通知以实际取消结果为准，审计与业务同事务。B 卖家静默下架先于 C 关单，买家待交易商品由 B 按锁内事实恢复。E 使用 A 锁内 role 拒绝管理员目标。

缺失会话返回 409 `CONVERSATION_REQUIRED`，不补建、不逐笔绕过、不自动重试。单次受控并发不能排除其他死锁风险。本轮未进行压力测试和 C/E HTTP 端到端验收。复现与证据见 [C/E 验收资产](acceptance/m04-ce/README.md)。
