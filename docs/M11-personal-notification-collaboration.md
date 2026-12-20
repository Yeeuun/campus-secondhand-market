# M11 独立个人系统通知 A 侧协作说明

需求基线为 Sprint 2 SRS V2.6 的 FR-P2-11-02、AC-11-2、BR-P2-11-03、BR-P2-11-04。本实现只负责通知存储、幂等、读取及展示；B 负责订阅匹配算法及触发。

## 内部调用

`NotificationService.notifySubscriptionMatch(long recipientId, long sellerId, long itemId, String itemTitle): boolean`

正式冻结接口为 `com.campusmarket.m11notification.NotificationService.notifySubscriptionMatches(long sellerId, long itemId, String itemTitle, List<Long> recipientIds): int`。返回实际新增条数。空列表返回 0，重复 ID、本人、无效或非活跃账号和双向拉黑对象被过滤。原单条接口继续兼容。调用必须加入已有可写事务。独立 MySQL 批量专项 1/1 通过。

B 负责 `keyword_subscription` 表、订阅管理、事务外语义扩展及发布触发。发布前完成候选匹配并在同一事务中按 ID 升序预锁卖家和全部候选用户。现有 `ItemService.publish` 已先锁卖家，发布后直接调用批量接口仍可能逆序；B 须在该锁之前完成预锁，或与 A 协调调整事务编排。批量接口内部也按 ID 升序锁定并复核拉黑关系。此接口不会创建会话或调用模型。

`true` 表示新建一条通知；`false` 表示本人商品、任意方向拉黑、非活跃用户或已存在相同商品通知。方法要求已有可写事务，并在该事务中取得收件人和卖家用户行锁后复核拉黑。通知插入与源事务一起提交或回滚，不创建会话，不写入 message。

**锁顺序前置条件**：`ItemService.publish` 通过 `AccountLockPort.isActiveLocked(sellerId)` 先锁卖家。B 需在同一可写事务中，在该锁之前按 ID 升序预锁卖家和全部收件人，再执行发布及批量通知。调用时重新检查拉黑和唯一键。若匹配依赖入库后的商品 ID，需调整事务编排并核对商品→订单→用户→会话→消息的全局顺序。当前 B 发布业务尚未接入验证。

批量签名已与 B 确认。数据库 `UNIQUE(user_id,type,ref_id)` 保证重复命中仅一条。B 的候选过滤需排除本人商品及双向拉黑，A 在写入前再次复核。

## REST 与前端

- `GET /api/v1/notifications?beforeId=&limit=` 返回 `items`、`nextBeforeId`、`unreadCount`；默认每页 30，允许 1–100，按 ID 倒序。
- `PUT /api/v1/notifications/{id}/read` 仅更新当前用户所属通知；其他用户的通知返回 404，重复已读安全。
- `PUT /api/v1/notifications/read-all` 仅更新当前用户未读通知，返回更新条数。

接口复用 M01 Session、CSRF 和 `ApiResponse`。没有面向普通用户的通知创建 REST 接口。前端仅将 `refType=item` 的通知链接到现有 `/items/{id}`，商品售出、下架或不可见时继续由原商品详情页处理。

## 迁移与验收边界

迁移草案为 `database/migrations/drafts/M11__user_notification_number_pending.sql`，正式编号须团队协调。未执行正式数据库迁移。A 的 H2 测试使用合成匹配调用验证去重、回滚、权限、CSRF、分页、已读及不创建会话；B 的真实订阅匹配、发布事务接入和双向过滤链路需 A/B 联调后单独验收。
