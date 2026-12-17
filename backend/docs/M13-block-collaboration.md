# M13 拉黑关系协作约定

数据库草案位于 `database/migrations/drafts/M13__user_block_number_pending.sql`。迁移编号待团队确认，不应直接执行草案文件。`user.id` 与两个外键均为 BIGINT。主键覆盖主动拉黑方向，反向索引覆盖被拉黑方向。

REST：`POST /api/v1/blocks` 请求 `{"blockedId": 123}`；`GET /api/v1/blocks` 返回当前用户拉黑列表；`DELETE /api/v1/blocks/{blockedId}` 解除当前用户主动建立的关系。POST 和 DELETE 幂等，操作者来自 Session 认证上下文，写请求沿用 CSRF。

内部 Java 接口：`BlockService.isEitherBlocked(long first, long second)`、`hasBlocked(long actor, long target)`、`blockedRelations(long actor, Collection<Long> targets)`、`activelyBlocked(long actor, Collection<Long> targets)`。两个批量方法返回命中的目标用户 ID 集合，可用于 B/C 的推荐、撮合和新下单过滤，避免逐人查询。调用方负责在需要事务一致性的写流程中先锁双方账号。

写操作统一以 ID 升序锁定两个 `user` 行，然后检查拉黑关系，再锁会话或订单行并写入。M05 创建和普通消息发送遵守此顺序。M05 创建流程已有商品行预锁，发送流程先读会话以取得参与者，正式会话行锁在账号锁之后。系统通知写入路径不使用普通消息屏蔽校验，历史消息和会话不删除。双向拉黑必须两条关系都解除后才能恢复普通交互。
