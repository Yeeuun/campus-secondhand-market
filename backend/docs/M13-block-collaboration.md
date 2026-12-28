# M13 拉黑关系协作约定

数据库草案位于 `database/migrations/drafts/M13__user_block_number_pending.sql`。迁移编号待团队确认，不应直接执行草案文件。`user.id` 与两个外键均为 BIGINT。主键覆盖主动拉黑方向，反向索引覆盖被拉黑方向。

REST：`POST /api/v1/blocks` 请求 `{"blockedId": 123}`；`GET /api/v1/blocks` 返回当前用户拉黑列表；`DELETE /api/v1/blocks/{blockedId}` 解除当前用户主动建立的关系。POST 和 DELETE 幂等，操作者来自 Session 认证上下文，写请求沿用 CSRF。

内部 Java 接口：`BlockService.isEitherBlocked(long first, long second)`、`hasBlocked(long actor, long target)`、`blockedRelations(long actor, Collection<Long> targets)`、`activelyBlocked(long actor, Collection<Long> targets)`。两个批量方法返回命中的目标用户 ID 集合，可用于 B/C 的推荐、撮合和新下单过滤，避免逐人查询。调用方负责在需要事务一致性的写流程中先锁双方账号。

Sprint 1 全局行锁顺序为商品 → 订单 → 用户 → 会话 → 消息，同类多行遵循既有确定顺序。M13 拉黑操作不锁订单或会话，只按 ID 升序锁双方用户行后写关系。M05 创建和发送先锁商品、再锁用户，正式会话行锁在用户锁之后。系统通知路径不使用普通消息屏蔽校验，历史消息和会话不删除。双向拉黑必须两条关系都解除后才能恢复普通交互。

## Sprint 2 SRS V2.3 协作边界

拉黑静默生效，不向对方发送普通消息或系统通知。双方仍可浏览公开主页与普通商品详情。管理员账号可作为普通交易用户被拉黑，治理接口的管理员授权、审核、下架、封禁、举报处置、巡检及合法系统通知不受交易屏蔽影响。

C 的新下单与接受 `pending_confirm` 操作，均须保持现有商品 → 订单 → 用户 → 会话 → 消息顺序：先完成相关商品及订单预锁，再在同一可写事务中按 ID 升序锁定相关用户行；取得用户锁后调用 `isEitherBlocked(buyerId, sellerId)`，命中即拒绝，随后才可执行订单状态变更及通知。不能只在事务外查一次关系，也不能为了拉黑检查提前获取用户锁。已有 `pending_confirm` 可取消、拒绝，但不得接受；`pending_trade` 可取消、完成；`completed` 可查看。订单状态与角色规则继续由 C 的订单服务判定。

B 的个性化推荐、求购双向撮合及各自降级结果均使用 `blockedRelations(currentUserId, candidateIds)` 批量排除任一方向存在关系的目标用户。普通商品详情不做拉黑隐藏。若 B/C 将来实施会写入交易关系的流程，应在同一事务内依全局顺序锁定所需商品、订单和参与账号，并在取得账号锁后复核；只读批量过滤不需要账号行锁。
