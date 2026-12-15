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
