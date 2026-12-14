# M02 商品与 M03 检索收藏集成说明

本说明对应 `lyj` 分支。M02/M03 只读写 `item`、`item_image`、`favorite`；身份、分类、订单、评价、会话和管理员流程通过各模块 Service 契约协作，不直接访问其他模块的表或 Repository。后端为 Java 17、Spring Boot、Spring JDBC/JdbcTemplate、MySQL 8；前端为 Vue 3、Vite、Vue Router、Axios、Tailwind（CDN）。

## 用户 REST API

路径均以 `/api/v1` 开头，响应统一为 `{code,message,data}`。操作人只从服务端 Session 读取，请求体不接收可信 `userId`。

| 方法与路径 | 请求或参数 | 成功结果及规则 |
| --- | --- | --- |
| `POST /items` | `{title,categoryId,price,condition,description,imageUrls}` | 200，`{id,status:"on_sale",auditStatus:"pending"}`；先发后审。标题 2–40 字、价格 0–99999.99 两位小数、成色 1–4、描述 ≤1000 字、图片 1–9 张 |
| `PUT /items/{id}` | 同发布 | 仅本人，且仅在售或卖家自主下架可编辑；已售、管理员强制下架返回 409；编辑后重新待审 |
| `GET /items` | `keyword,categoryId,minPrice,maxPrice,conditions,page,pageSize` | 200，`{items,total,page,pageSize}`；只返回在售，关键词截断 50 字，`pageSize` 1–50 |
| `GET /items/mine` | 同上，可加 `status` | 仅本人发布，含已售与已下架 |
| `GET /items/by-seller/{sellerId}` | `status=on_sale\|sold&page&pageSize` | 供 A 组装个人主页的在售与历史已售 |
| `GET /items/{id}` | 路径 ID | 详情；已售/已下架仅卖家本人、关联订单用户、管理员可见，否则 403 |
| `PUT /items/{id}/status` | `{action:"off_shelf"\|"on_shelf"}` | 仅本人；已售不可下架或重上，管理员强制下架与审核驳回不可重上，409 |
| `POST /uploads` | multipart：`file`、`usage=avatar\|item\|review` | 201，`{url,usage}`；单张 ≤5MB，jpg/jpeg/png，校验文件头与可解码性，返回相对 URL |
| `POST /favorites` | `{itemId}` | 幂等收藏，商品不存在 404 |
| `DELETE /favorites` | `itemId` | 幂等取消 |
| `GET /favorites` | `page,pageSize` | 收藏分页，商品字段由 M02 的查询契约组装 |

卡片字段：`id,title,price,condition,coverUrl,status,createdAt`。详情在此基础上增加 `sellerId,categoryId,categoryName,description,auditStatus,offShelfSource,rejectReason,images,seller,favorited,reviews,reviewsAvailable`。日期统一为 `yyyy-MM-dd HH:mm:ss` 字符串。下架原因只通过 `rejectReason` 返回，不额外暴露审核备注。

## 模块接入条件

- **A 身份与账号**：登录后向 Session 写入 `userId`（Long）与 `role`（`admin`/`user`）。B 的 `CurrentUser` 只读这两个键，缺失返回 401 `SESSION_EXPIRED`。详情页卖家资料通过 `UserQueryPort.findSeller` 获取；商品下架后通过 `ConversationPort.markReadOnlyByItem` 将会话置为只读，原消息保留。
- **C 订单**：见下一节。
- **D 评价**：实现 `ReviewQueryPort.listByItem(itemId,limit)`，返回已买评价；未实现时详情 `reviewsAvailable=false`，前端提示“评价服务暂不可用”，不影响商品主体展示。
- **E 管理员与分类**：审核与强制下架入口按 SRS 归 E，B **不暴露** `/items/{id}/audit`、`/force-off-shelf` 等管理员 REST 接口。E 在同一事务中调用 `ItemAuditPort.approve/reject`、`ItemGovernancePort.forceOffShelf/forceOffShelfBySeller` 并自行写 `audit_log`。分类通过 `CategoryQueryPort.exists/findName` 提供；未实现时跳过分类存在性校验，`categoryName` 为空，前端显示“未分类”。

以上对 A/C/D/E 的依赖全部用 `ObjectProvider` 可选注入：未提供实现时 B 可独立启动，只降级对应展示与联动，不会启动失败。

## 与 C（M04）的契约对应

C 在 `ymz` 分支公布了 `com.campusmarket.m04order.service.OrderItemPort`。B 的 `ItemTradePort` 与之逐方法对应，命名与语义已对齐；B 不 import C 的包，保证本分支可独立编译。

| C 期望 | B 提供（`ItemService`） | 说明 |
| --- | --- | --- |
| `OrderItemPort.lockById(long)` | `ItemTradePort.lockById(Long)` | `SELECT ... FOR UPDATE`；不存在返回 `null`，在售复核由 C 同事务完成 |
| `OrderItemPort.markSold(long)` | `ItemTradePort.markSold(Long)` | 商品转 `sold`，未更新到行抛 409 |
| `OrderItemPort.restoreOnSaleIfSold(long)` | `ItemTradePort.restoreOnSaleIfSold(Long)` | 仅 `sold → on_sale`，管理员强制下架保持下架 |
| C 的 `LockedItem(itemId,sellerId,status)` | `ItemSnapshot(itemId,sellerId,title,price,status)` | 字段为超集，适配器取前三项 |

B 下架时调用 `OrderClosePort.closePendingForOffShelf(itemId)`，签名对齐 C 的 `OrderModuleCollaborationService.closePendingForOffShelf(long)`；取消来源由 C 固定写 `system`。合并时只需一个适配器 Bean：

```java
@Component
class M04ItemAdapter implements OrderClosePort {
    private final OrderModuleCollaborationService orders;
    M04ItemAdapter(OrderModuleCollaborationService orders) { this.orders = orders; }
    public int closePendingForOffShelf(long itemId) { return orders.closePendingForOffShelf(itemId); }
}
```

反向同理：C 侧适配器把 `OrderItemPort` 的三个方法委托给 B 的 `ItemTradePort`。C 合入 main 后，也可以让 `ItemService` 直接 `implements OrderItemPort` 并删除适配器。锁顺序统一为**先锁商品行、再处理订单行**，下架与接单共用该顺序以避免死锁。

## 详情可见性与会话协作（V1.4）

`ItemService.visibility()` 按下表判定，`detail()` 依据级别裁剪返回内容：

| 商品状态 | 可见者 | 返回形态 |
|---|---|---|
| `on_sale` | 所有登录用户 | 完整详情 |
| `sold` | 卖家、管理员、关联订单用户、会话参与者 | 完整详情 |
| `off_shelf` + `off_shelf_source=seller` | 卖家、管理员、原会话参与者 | 参与者为**基础详情** |
| `off_shelf` + `off_shelf_source=admin` | 卖家（含下架原因）、管理员 | 会话参与者**禁止**（403） |

基础详情 `restricted=true`，只返回标题、价格、成色、封面图、状态与下架来源；描述、卖家资料、其余图片、收藏态、评价均不下发，前端隐藏对应区域并提示「该商品已由卖家下架，仅可查看基础信息」。

跨模块端口：

| 端口 | 方向 | 方法 | 用途 |
|---|---|---|---|
| `ConversationAccessPort` | A → B | `hasConversationForItem(itemId, userId)` | 会话访问查询（只读），判定原会话参与者；未实现时降级为不可见 |
| `ConversationPort` | A → B | `markReadOnlyByItem(itemId)` | 下架或售出后把相关会话转为只读 |
| `AccountStatusPort` | A → B | `isActive(userId)` | 订单取消后恢复在售前校验卖家账号；**正式环境缺失或异常时按「无法确认」处理，不恢复在售**；`m02-standalone` 下按有效处理 |
| `PendingTradeQueryPort` | C → B | `findPendingTradeItemIds(sellerId)` | 卖家封禁时识别「待交易中的已售商品」一并下架；**正式环境缺失或异常时抛 503 阻止本次封禁处置并回滚**；`m02-standalone` 下降级为只下架在售商品 |
| `ItemQueryPort` | B → C、A | `findStatus(itemId)` | 下单前校验在售、已售禁止未沟通用户发起新会话 |
| `ItemTradePort` | B → C | `lockById(itemId)` → `ItemSnapshot(itemId, sellerId, title, price, status, coverUrl)` | 交易锁商品行并返回快照，`coverUrl` 供订单快照使用 |
| `ItemTradePort` | B → C | `restoreOnSaleIfSold(itemId)` → `RESTORED_ON_SALE` / `KEPT_UNAVAILABLE` | 订单取消后释放商品；不回调订单与会话，避免循环调用 |

两个会话接口职责分开：`ConversationAccessPort` 只查询，`ConversationPort` 只做下架回调。集成方按 A 的现有实现提供适配 Bean：

```java
@Bean
ConversationAccessPort conversationAccessPort(ConversationEligibilityService eligibility) {
    return eligibility::isParticipant;
}
```

前端「确认下单」入口由 A 的 `GET /api/v1/conversations/by-item/{itemId}/me` 决定，返回 `{itemId, hasConversation, canOrder}`；B 的详情页只用 `canOrder` 控制按钮可用性，不自行拼接商品状态。

## 订单取消与商品恢复契约

`ItemTradePort.restoreOnSaleIfSold(itemId)` 返回 `RestoreOutcome`（`RESTORED_ON_SALE` / `KEPT_UNAVAILABLE`）：

| 场景 | 处理 | 返回值 |
|---|---|---|
| 商品已在售 | 幂等，不改状态 | `RESTORED_ON_SALE` |
| 商品不存在或已下架 | 不动 | `KEPT_UNAVAILABLE` |
| 管理员强制下架 | 保持下架 | `KEPT_UNAVAILABLE` |
| 审核驳回 | 转下架，原因「商品审核未通过，请修改后重新发布」 | `KEPT_UNAVAILABLE` |
| 卖家账号停用 | 转下架，`source=admin`，原因「卖家账号已停用」 | `KEPT_UNAVAILABLE` |
| 卖家账号无法确认（正式环境） | **抛 503 `DEPENDENCY_UNAVAILABLE`**，调用方事务回滚后重试 | — |
| 商品信息或图片缺失 | 转下架，`source=seller` | `KEPT_UNAVAILABLE` |
| 正常 | 恢复 `on_sale`，`off_shelf_source` 清空 | `RESTORED_ON_SALE` |

三条约束：

1. **审核状态**：`rejected` 不恢复；`pending` 按先发后审规则正常恢复在售。
2. **不静默降级**：账号状态无法确认时抛 503 让调用方回滚，既不会错误恢复在售，也不会擅自下架商品。
3. **不回调下游**：本方法只改商品状态，不调用 `OrderClosePort`、`ConversationPort`。它由 C 在取消订单事务内调用，反向回调 C 会形成循环调用；会话只读与订单关闭由 C 在自己的取消流程中处理。

## 封禁联合处置：B 侧事务契约

供 E（M08）编排封禁流程时参考。B 只负责商品状态处理，不负责编排。

### B 提供的入口

| 方法 | 用途 |
|---|---|
| `ItemGovernancePort.forceOffShelfBySeller(sellerId, adminId, reason)` → `int` | 批量下架：在售商品 + 待交易中的已售商品，返回实际下架件数 |
| `ItemGovernancePort.forceOffShelf(itemId, adminId, reason)` | 单件强制下架 |

### 事务与失败语义

- B 的方法标注 `@Transactional`（传播 `REQUIRED`），**加入调用方事务**，不自行提交
- 任一步失败抛异常后整体回滚，不会留下「订单已取消但商品仍可交易」的中间态
- 依赖不可用时抛 `DEPENDENCY_UNAVAILABLE`(503)，由上层事务回滚后重试：

| 依赖 | 缺失或异常时的行为 |
|---|---|
| `PendingTradeQueryPort`（待交易商品范围） | 抛 503，整个封禁处置回滚 |
| `AccountStatusPort`（账号状态，用于订单取消恢复） | 抛 503，取消事务回滚 |

### 下架范围

- **包含**：`on_sale` 商品、`pending_trade` 订单对应的 `sold` 商品
- **不包含**：已完成交易的 `sold` 商品（避免误伤历史成交记录）
- B 不读取 `trade_order` 表，范围由 C 的查询结果决定

### 锁顺序与预锁方案

全局顺序保持 **商品 → 订单 → 用户 → 会话 → 消息**，多行按 ID 升序，封禁不设业务特例。

封禁业务天然是「先封用户 → 再关单 → 再下架」，与全局顺序相反，因此建议采用预锁：

1. 事务开头按 ID 升序 `SELECT ... FOR UPDATE` 预锁候选 `item` 行与 `trade_order` 行（只锁不改）
2. 再锁 `user` 行并更新封禁状态
3. 最后统一下架商品、关闭订单、写审计

这样实际取锁顺序仍是 item → order → user，与其他流程一致。

### 两个必须注意的时序点

1. **预锁后要重新校验处置范围**：预锁到实际处置之间可能有并发下单或订单状态变化，必须按最新状态重新确认哪些商品仍需下架，不能直接用预锁时的快照。
2. **待交易商品范围必须在关单之前确定**：`findPendingTradeItemIds` 只查询 `pending_trade` 状态的订单，一旦先关闭订单再查询，结果会变空，原本待交易的商品会被遗漏。正确顺序是「查询候选 → 预锁 → 校验 → 关单 → 下架」。

### 两个接口的下游联动行为不同

| 接口 | 是否回调下游 | 说明 |
|---|---|---|
| `restoreOnSaleIfSold`（订单取消释放商品） | **不回调** | 由 C 在取消订单事务内调用，反向回调 `OrderClosePort` 会形成 C→B→C 循环；会话只读与订单关闭由 C 的处理流程负责 |
| `forceOffShelf` / `forceOffShelfBySeller`（主动下架） | **会回调** | 内部调用 `notifyDownstream`：`OrderClosePort.closePendingForOffShelf(itemId)` 关闭待确认订单，`ConversationPort.markReadOnlyByItem(itemId)` 将会话转只读 |

编排封禁时，如果 E 已经自行关闭订单和会话，可以直接调用下架接口，B 的回调是幂等补齐，不会重复产生副作用；但要注意回调发生在 B 的事务内，锁顺序需一并纳入核对。

## 并发与锁顺序约定

团队统一顺序：**商品 `item` → 订单 `trade_order` → 用户 `user` → 会话 `conversation` → 消息 `message`**，多行锁按 **ID 升序** 获取。

B 侧的执行情况：

| 场景 | 取锁方式 | 是否满足约定 |
|---|---|---|
| 编辑、上下架、审核 | `SELECT ... FROM item WHERE id = ? FOR UPDATE` | 单行，满足 |
| 交易锁商品 `lockById` | 同上，由 C 在同一事务内复核状态 | 单行，满足 |
| 封禁批量下架 `forceOffShelfBySeller` | 先汇总「在售 + 待交易已售」商品 ID，**用 `TreeSet` 升序**，再逐件 `FOR UPDATE` | 多行按 ID 升序，满足 |
| 取消订单恢复 `restoreOnSaleIfSold` | 不加锁读状态后条件更新，由 C 的事务与行锁保证一致性 | 与 C 既有顺序一致 |

未覆盖的部分：封禁涉及批量商品、订单与用户锁，最终处置流程需 B/C/E 一起核对事务边界后再定，本轮不单方面调整既有锁策略，并发死锁验证放到正式联调。

## 数据库与配置

- 迁移：`database/migrations/drafts/V006__m02_m03_item.sql`。放在 `drafts/` 是因为团队约定未定版迁移先入草稿区；`V001/V002` 已被 M01/M05 占用，A 的 `V003=m01_bio`、`V004=m05_system_notice`、`V005=m01_m05_timestamps` 也已占用，故顺延取 `V006`，编号待全组统一后再定版。只建 `item`、`item_image`、`favorite`，不建 `user`/`category`，不建物理外键（`seller_id`、`category_id` 为逻辑引用）。回滚：`DROP TABLE favorite; DROP TABLE item_image; DROP TABLE item;`。
- 演示数据：`database/seed/m02_m03_demo.sql`，幂等，只写上述三表；`/uploads/demo/*.jpg` 为本机预览图片，被 `.gitignore` 排除，不入库。
- 配置项（均有默认值，不改团队 `application.yml`）：`m02.upload-dir`（默认 `./uploads`）、`m02.allowed-image-types`（默认 `jpg,jpeg,png`）、`m02.dev-auth`（默认关闭）。
- 上传体积通过 `UploadWebConfig` 的 `MultipartConfigElement` Bean 设为单张 5MB、单请求 60MB。若团队后续在 `application.yml` 统一配置 `spring.servlet.multipart`，删除该 Bean 即可。
- `m02.dev-auth=true` 时启用 `DevAuthFilter`，用 `X-Debug-User-Id`/`X-Debug-Role` 请求头模拟 A 的登录态，仅供本机联调，正式环境不得开启。

## 前端接入

联调期前端骨架由 A 统一维护。B 只提交业务片段，不修改 A 的 `src/api/m01`、`router`、`App.vue`、`main.js`、`package.json`、`vite.config.js`：

| B 文件 | 说明 |
|---|---|
| `frontend/src/api/m02/index.js` | 复用 `../m01/http.js`（自动带 Cookie 与 `X-CSRF-TOKEN`），统一取 `data.data` |
| `frontend/src/views/items/{ItemList,ItemDetail,ItemPublish,MyItems,Favorites}.vue` | 检索列表、详情、发布/编辑、我的发布、收藏 |
| `frontend/src/components/items/{ItemCard,ImageUploader}.vue` | 商品卡片、多图上传 |
| `frontend/src/utils/items.js` | 商品状态与成色字典（`STATUS_CLASS` 为语义类名） |

A 只需在路由表挂 5 条（`/publish` 必须排在 `/:id` 之前）：

```js
{ path: '/items', component: () => import('./views/items/ItemList.vue') },
{ path: '/items/publish', component: () => import('./views/items/ItemPublish.vue') },
{ path: '/items/:id', component: () => import('./views/items/ItemDetail.vue') },
{ path: '/me/items', component: () => import('./views/items/MyItems.vue') },
{ path: '/me/favorites', component: () => import('./views/items/Favorites.vue') },
```

### 给 A 的联调申请单（B 不代改）

1. **样式依赖：无**。5 个页面与 2 个组件均使用自包含 `<style scoped>`，不依赖 Tailwind 或任何 UI 库，A 的 `package.json` 不需要新增依赖，也不需要额外引入全局样式。
2. **CSRF 覆盖**：`POST /items`、`PUT /items/{id}`、`PUT /items/{id}/status`、`POST /favorites`、`DELETE /favorites`、`POST /uploads` 需要 A 的 CSRF 过滤器覆盖，B 不自校验 CSRF；前端已由 `m01/http.js` 自动附 `X-CSRF-TOKEN`。
3. **上传返回结构**：`POST /uploads` 返回 `201 {code:'OK', data:{url:'/uploads/...'}}`。A 的 `uploadAvatar` 目前取 `.data.data`，需要改为 `.data.data.url`。
4. **当前用户**：B 详情页调用 A 的 `getMe({ silent: true })` 判断卖家身份，字段兼容 `userId` 或 `id`。
5. **会话参与者判定**：V1.4 的详情可见性依赖 A 的会话数据。B 分支不能 import `m05message`，因此在 `m02item` 定义 `ConversationAccessPort.hasConversationForItem(itemId, userId)`，与下架回调用 `ConversationPort` 分开；需要 A 在集成分支提供适配 Bean 转调 `ConversationEligibilityService.isParticipant`（见下方「详情可见性与会话协作」）。
6. **封禁联动缺口（V1.4 4.4.4）**：卖家封禁要求「在售 + 待交易中的已售」商品统一下架。B 目前只能识别在售商品；「待交易中的已售」需 C 提供查询（如 `findPendingTradeItemIds(sellerId)`），B 拿到后再补，避免误伤已完成订单的商品。

### 路由挂载（A 的 `src/router/index.js`）

```js
import ItemList from '../views/items/ItemList.vue'
import ItemDetail from '../views/items/ItemDetail.vue'
import ItemPublish from '../views/items/ItemPublish.vue'
import MyItems from '../views/items/MyItems.vue'
import Favorites from '../views/items/Favorites.vue'

// routes 中，publish 与 mine 必须排在 :id 之前
{ path: '/items', name: 'items', component: ItemList, meta: { requiresAuth: true } },
{ path: '/items/publish', name: 'item-publish', component: ItemPublish, meta: { requiresAuth: true } },
{ path: '/items/mine', name: 'my-items', component: MyItems, meta: { requiresAuth: true } },
{ path: '/items/:id(\\d+)', name: 'item-detail', component: ItemDetail, meta: { requiresAuth: true } },
{ path: '/favorites', name: 'favorites', component: Favorites, meta: { requiresAuth: true } },
```

注意：**未挂载这 5 条路由时，Vite 会把 B 的页面排除在 module graph 之外**，`vite build` 仍显示成功，但实际没有编译这些页面（实测产物停在 192 kB / CSS 22 kB）。挂载后产物为 219 kB / CSS 45 kB，可用 `restricted`、`canOrder` 等关键字确认产物确实包含 B 的代码。

## 已验证与边界

2026-12-13 在本机以真实 MySQL、真实 HTTP 验证：发布返回 `on_sale/pending`；列表组合筛选与分页；卖家下架/上架；他人访问已下架详情 403；无 Session 401；收藏增删与列表（经 M02 契约组装）；1.6MB 图片上传成功、非法格式 400；参数校验 400；商品不存在 404；迁移在空库建表成功且 seed 可重复执行。

这些验证使用 `m02.dev-auth` 模拟登录态，**不代表**与 A/C/D/E 的正式联调成功；订单、评价、分类、审核链路需各模块实现对应契约后再验。异常处理：`ModuleExceptionHandler` 以 `basePackages` 限定在 M02/M03，不覆盖团队 `GlobalExceptionHandler` 对其他模块的行为；另设全局 `UploadExceptionHandler` 专管 multipart 异常（解析先于 Controller，模块级 Advice 接不到），只影响上传类请求。

测试用例与执行记录见 `docs/M02_M03_TEST_CASES.md`（已执行 44 项全部通过，待联调 7 项）。
