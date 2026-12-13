# M05 API 契约

实现依据：Sprint 1 SRS §4.5、§5、§6，仓库两份一期设计说明书。以下 DTO、分页和已读路由是本次自定义实现，待团队冻结。基线与来源核对见后续开发准备文档。

所有接口使用 /api/v1、ApiResponse 和 M01 Session。先 GET /auth/csrf，保留 Cookie；POST 带 X-CSRF-TOKEN。操作者只取 Session，客户端 senderId、buyerId 不作为身份。用户／商品／会话／消息 ID 均为 BIGINT/Java long。

| 方法及路径 | 参数 | 成功 data（HTTP 200） |
|---|---|---|
| POST /conversations | `{ "itemId":90005001 }` | Thread；重复调用复用同一个 id |
| GET /conversations | beforeId 可选，limit 默认30、范围1–50 | `{items:[Thread],nextBeforeId:null,totalUnread:0}` |
| POST /conversations/{id}/messages | `{ "content":"明天 18:30 图书馆见" }` | `{id,senderId,content,createdAt}` |
| GET /conversations/{id}/messages | beforeId 或 afterId 二选一，limit 默认30、范围1–50 | `{conversation:Thread,items:[Message],nextBeforeId,hasMore}` |
| POST /conversations/{id}/read | `{ "messageId":123 }` | null；补充设计，持久化本人单调已读游标 |

Thread 字段：id、itemId、itemTitle、itemStatus、peer（id、nickname、avatarUrl、status）、unreadCount、lastMessageAt、readOnly、readOnlyReason。peer 使用 M01 内部无邮箱账号摘要；不返回邮箱、role、验证码或 Session。已下架／封禁仍可由可登录参与者读取历史。商品依赖不可用保留标题快照、status=unavailable，不能把快照当成实时商品。

V1.1 追加 itemThumbnailUrl、itemPrice、buyer（由服务端根据会话身份判断），旧字段不变；B未提供图片或价格时为null。会话头像／昵称跳转 /profiles/{peer.id}，不通过昵称定位。C下单尚未接入，在售且 buyer=true、会话可写时入口仅显示待接入提示。

会话列表按创建 ID 降序稳定翻页，未按最后活动重新排序；totalUnread 包含全部本人会话。历史首次查询最近一页，以 ID 升序返回；nextBeforeId 用于向前翻页。afterId 为最后已显示消息 ID，取其后的最早一页（升序）；hasMore 时后续轮询继续推进，避免漏掉突发消息。两种游标不可同时传，必须为正数；不使用时间戳作为分页键。

已读时机：打开选中会话并成功展示最新页／增量页，且页面可见时，提交该页最后消息 ID；GET 不隐式修改已读。只允许标记该会话已存在的消息，旧游标不会倒退。自己发出的消息不计本人未读。

| HTTP / code | 场景 |
|---|---|
| 400 INVALID_INPUT | 空白、超500 Unicode码点、无效游标／页大小 |
| 400 CONTACT_BLOCKED | 联系方式、链接或配置的屏蔽词命中；消息不入库 |
| 400 SELF_CONVERSATION | 咨询自己的商品 |
| 401 SESSION_EXPIRED | 未登录／会话过期 |
| 403 FORBIDDEN / CSRF_INVALID / ACCOUNT_BANNED | 非参与者、CSRF、操作者封禁；复用 M01 |
| 404 CONVERSATION_NOT_FOUND / ITEM_NOT_FOUND | 资源不存在或商品不可咨询 |
| 409 ITEM_NOT_OPEN | 非在售商品首次咨询（暂定策略） |
| 409 CONVERSATION_READ_ONLY | 下架、对方账号不可用、商品缺失或状态未知 |
| 503 ITEM_SERVICE_UNAVAILABLE / DATABASE_UNAVAILABLE | B 未接入／消息数据服务不可用 |

V1.1 微信／QQ等单纯平台词和先款等为软提示，不影响发送。明确账号的旧拦截保留为暂定规则。被拒消息不写入、不增加未读；词表和例外边界见 Sprint1-V1.1需求变更影响分析。

readOnlyReason 为 ITEM_OFF_SHELF、ACCOUNT_UNAVAILABLE 或 ITEM_UNAVAILABLE。所有错误沿用统一响应，不返回 SQL 或内部异常。发送不自动重试；网络中断后的人工重发可能重复，消息幂等令牌未纳入本轮基线。

B 前端入口：成功调用 createConversation(itemId) 后跳转 `/messages?conversation=返回ID`；也可链接 `/messages?itemId=商品ID` 由用户确认咨询。M01 登录后保留白名单内的消息路由。没有模拟商品详情页。

## V1.2 系统通知
历史消息增加 `msgType`（`text` 或 `system_notice`）。系统通知 `senderId` 为 null，只有指定接收方可读取和计入未读；会话列表的 `lastMessagePreview` 仅取当前用户可见消息。普通 HTTP 发消息只能创建 text；显式提交 `msgType` 或 `msg_type` 会被拒绝。通知由可信的服务端 Java 接口写入，详见模块协作说明。

## V1.4 当前买家会话与下单提示

`GET /api/v1/conversations/by-item/{itemId}/me`，要求有效 Session，无请求体、不接收买家 ID。成功时统一返回：

```json
{"code":"OK","message":"操作成功","data":{"itemId":31,"hasConversation":true,"canOrder":true}}
```

`hasConversation` 仅表示当前用户作为买家与该商品真实卖家已有精确会话；卖家本人始终为 false。`canOrder` 还要求商品 `on_sale`、双方账号 active。已售商品的既有买家会话可返回 `hasConversation=true,canOrder=false`。本接口只读，C 下单事务仍须重新校验商品、双方身份、会话、库存与并发状态。

未登录/会话失效返回 401 `SESSION_EXPIRED`，当前用户被封禁返回 403 `ACCOUNT_BANNED`，非法商品 ID 返回 400 `INVALID_INPUT`，商品不存在返回 404 `ITEM_NOT_FOUND`；B 商品依赖主动报不可用时沿用 503 `ITEM_SERVICE_UNAVAILABLE`。
