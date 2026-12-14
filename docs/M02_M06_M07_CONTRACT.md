# M02/M03 与 M06/M07 对接说明

面向 D（M06 评价、M07 举报）的联调文档。

本轮核对基线：`lzy@24c9926`（D）对照 `integration/abc@e0eab05`（A/B/C 集成分支），逐文件比对，非推测。

> **状态更新**：D 已在 `1bdf22c` 按第二节口径收敛，并在 `3414b3f` 补回前端页面。当前 `lzy` 与 `abc` 可无冲突合并、编译与启动均通过，最新状态见第八节。第二节保留为当时的核对记录。

## 一、本轮核对结论

D 已经把我方上一轮提出的四处缺口全部补齐，能力层面已经具备：

| 上一轮缺口 | D 的落地 | 状态 |
|---|---|---|
| 返图 URL 正则不兼容月份目录 | `ReviewService` 已改为 `/uploads/(\d{6}/)?[A-Za-z0-9_-]+\.(jpg\|jpeg\|png)` | 已修复 |
| 未实现 `ReviewQueryPort` | `integration/abcd/DAdapters#itemReviews`，昵称走 A 的 `UserDirectoryService` | 已实现 |
| `ImagePort` 缺乏归属数据源 | 新增 `m01auth/service/UploadRecords` + `drafts/V009__shared_upload_record.sql`，A 的 `UploadController` 落库 | 已实现，待评审 |
| 举报目标校验 | `integration/abcd/DAdapters#teamTargets`，用 B 的 `findStatus` + 订单归属 | 已实现 |

另外确认：D 的 `/api/v1/reviews`、`/api/v1/reports` 能被 A 的 `M01SecurityConfiguration` 正常拦截（`securityMatcher("/api/**")` + `anyRequest().authenticated()`），强制登录 + CSRF 与平台规则一致，不需要 A 额外放行。

**但 `lzy` 仍然不能整树合并进 `integration/abc`**，原因见第二节。

## 二、合并口径（必须先达成一致）

`lzy@24c9926` 是把 ABCD 整棵树复制后改造的，相对 `integration/abc@e0eab05` 有 **51 个共同文件内容不一致**，且 **7 个 ABC 关键类缺失**：

```
m02item/service/AccountStatusPort.java
m02item/service/PendingTradeQueryPort.java
integration/ab/M01AccountStatusAdapter.java
m04order/integration/M02OrderItemAdapter.java
m04order/integration/M02OrderCollaborationAdapter.java
m04order/integration/M05OrderConversationAdapter.java
common/UploadRoot.java
```

证据：`lzy` 的 `ItemTradePort.ItemSnapshot` 没有 `coverUrl`，`restoreOnSaleIfSold` 返回 `void` 而非 `RestoreOutcome`，`ItemService` 没有 `isSellerActive` / `pendingTradeItemIds`。如果整树合并，会把 B 的封禁联动、账号 fail-closed、升序加锁、503 兜底整体回退，并让 C 的 `M02OrderItemAdapter`（依赖 `item.coverUrl()` 与 `RestoreOutcome` 分支）编译失败。

### 2.1 只取这四块

```
backend/src/main/java/com/campusmarket/m06review/
backend/src/main/java/com/campusmarket/m07report/
backend/src/main/java/com/campusmarket/integration/abcd/
database/migrations/drafts/V008__m06_m07_review_report.sql
database/migrations/drafts/V009__shared_upload_record.sql
```

其余路径一律以 `integration/abc` 为准。合并方式：D 先 `git merge origin/integration/abc` 到自己的分支，再按上述白名单取差异，不要反向把 `lzy` 整树合进 ABC。

### 2.2 `integration/abcd/OrderAdapters.java` 必须裁剪（阻断级）

`integration/abc` 已有 C 提供的三个订单端口实现：

```
m04order/integration/M02OrderItemAdapter.java          implements OrderItemPort
m04order/integration/M02OrderCollaborationAdapter.java implements OrderClosePort, OrderQueryPort, PendingTradeQueryPort
m04order/integration/M05OrderConversationAdapter.java  implements OrderConversationPort
```

而 `integration/abcd/OrderAdapters.java` 又各自声明了 4 个同类型 Bean，且没有 `@ConditionalOnMissingBean`：

```java
@Bean OrderItemPort orderItems(...)              // 与 M02OrderItemAdapter 重复
@Bean OrderConversationPort orderConversations(...) // 与 M05OrderConversationAdapter 重复
@Bean OrderClosePort closeOrders(...)            // 与 M02OrderCollaborationAdapter 重复
@Bean OrderQueryPort relatedOrders(...)          // 与 M02OrderCollaborationAdapter 重复
```

`OrderApplicationService` 是构造器按类型注入 `OrderItemPort` / `OrderConversationPort`，两个候选 Bean 会直接 `NoUniqueBeanDefinitionException`，应用启动失败。

**处理方式：删掉上述 4 个 `@Bean`，只保留 `reviewOrders`（`OrderPort`，这是 M06 自己的端口，ABC 侧没有）。**

## 三、B 提供给 D 的契约

### 3.1 商品存在性查询（M07 举报用）

```java
public interface ItemQueryPort {
    /** 在售 / 已售 / 已下架；商品不存在返回 null。 */
    String findStatus(Long itemId);
}
```

`findStatus` 返回 `null` 即视为商品不存在，`TargetPort` 可直接报 `TARGET_NOT_FOUND`。举报若还需卖家、标题等审计信息，请提出来，B 补 `findSummary(itemId)`，不要直接查 `item` 表。

### 3.2 商品详情评价区（M06 评价展示用）

```java
public interface ReviewQueryPort {
    List<ReviewView> listByItem(Long itemId, int limit);

    record ReviewView(
            String reviewerNickname,
            String level,              // good / medium / bad
            String content,
            LocalDateTime createdAt,
            Boolean autoDefault        // 系统自动好评
    ) {}
}
```

B 的 `GET /api/v1/items/{id}` 中 `reviews` 字段来自此端口，`limit` 固定传 5，D 侧再截断无副作用。`content` 为空且 `autoDefault=true` 时 B 前端渲染「默认好评」。B 侧对端口缺失是降级（`reviewsAvailable=false`），补上实现即自动生效。

## 四、仍需处理的问题

### 4.1 迁移脚本重复与编号冲突

| 问题 | 说明 |
|---|---|
| 重复脚本 | 根目录 `database/migrations/V001__d_review_report.sql` 与 `drafts/V008__m06_m07_review_report.sql` **内容完全相同**（1994 字节），删掉根目录那份 |
| 跨模块外键 | 根目录 `V002__d_shared_foreign_keys.sql` 指向 `item` / `trade_order` / `user`，这三张表都还是 drafts，迁移顺序无法保证，应按团队评审结论决定去留 |
| V007 撞号 | `lzy` 的 `drafts/V007__m04_order.sql` 与 ABC 的 `drafts/V007__m04_trade_order.sql` 同为 V007，Flyway 会拒绝启动 |
| 头部注释 | `V008` 开头仍写「Integration FKs are explicit in V002」，与现状不符 |

### 4.2 `common/` 包扩张需要 A 评审

ABC 的 `common/` 只有 5 个文件：`ApiResponse`、`ContentRiskPolicy`、`GlobalExceptionHandler`、`UploadRoot`、`UploadStorage`。

`lzy` 新增 11 个：`BusinessException`、`Page`、`Validation`、`security/ActorPort`，以及 `config/` 下 `ModuleConfiguration`、`TeamServiceConfiguration`、`ImageConfiguration`、`DemoActorConfiguration`、`DemoJdbcAdapters`、`WebSecurity`、`ProfileGuard`；同时修改了 `GlobalExceptionHandler` 与 `UploadStorage`。

`common` 由 A 统一维护，这些文件需 A 逐个确认后再进集成分支。其中 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 是新增文件，ABC 原本没有，不覆盖任何既有内容。

### 4.3 `upload_record` 表是评价发图的运行期依赖

正式环境 `ImagePort` 走 `DAdapters#teamImages → UploadRecords → upload_record`。该表在 `drafts/V009`，未评审通过前，带图评价会 400/500。A 批 V009 并保证上传时写入 `owner_id` / `usage` / `url` 后，这条链路才完整。

### 4.4 demo profile 的上传路由冲突

`demo/DemoController` 仍带 `@PostMapping("/api/v1/uploads")` 与 `@GetMapping("/uploads/{name}")`；A 的 `m01auth/controller/UploadController` 是 `@Profile("!m02-standalone")`，默认生效。同时启用 `demo` 时同一路径出现两个 mapping，Spring 报 `Ambiguous mapping` 启动失败。

`ProfileGuard` 只拦 `demo` 与 `integration`/`prod` 同时开启，拦不住「默认无 profile + demo」。另外 `/uploads/{name}` 只认 `[a-f0-9-]+\.(jpg|png)` 扁平名，读不到 `/uploads/202612/xxx.jpg`。

### 4.5 demo 环境是 H2，不能进集成库

`application-demo.yml` 是 `jdbc:h2:file:./.runtime/demo`，`demo/schema.sql` 用 `CREATE SEQUENCE`（MySQL 8 无此语法），并自建精简版 `user` / `item` / `trade_order`。这套配置一旦被激活会顶掉真实数据源，只能留在本地。

## 五、D 这版做对的地方（合并时保留，不需要改）

- `ModuleConfiguration.clock()` 用 `@ConditionalOnMissingBean`，会正确退让给 A 的 `m01Clock`，不产生重复定义
- `@EnableScheduling` 与 C 的 `OrderSchedulingConfiguration` 重复但无害
- `TeamServiceConfiguration` 用 503 `*_ADAPTER_REQUIRED` 兜底缺失端口，符合「正式环境不静默降级」的约定
- `ProfileGuard` 阻止 `demo` 与 `integration`/`prod` 同时开启，方向正确
- `ReportService` 用 `report_guard` 表做「同一举报人对同一对象」互斥，避免了应用层竞态

## 六、推进顺序

| 顺序 | 事项 | 归属 |
|---|---|---|
| 1 | 删除 `integration/abcd/OrderAdapters` 中 4 个重复的订单端口 Bean，只留 `reviewOrders` | D |
| 2 | 删根目录 `V001`/`V002`，`V007` 改名避开 ABC 的 `V007__m04_trade_order.sql` | D |
| 3 | 先 `merge origin/integration/abc`，按第二节白名单取差异，不要整树合并 | D |
| 4 | 评审 `common/` 11 个文件与 `GlobalExceptionHandler`、`UploadStorage` 改动 | A |
| 5 | 评审 `V008`（评价/举报表）、`V009`（上传记录表） | A |
| 6 | 删 `demo/DemoController` 的上传路由，或改成只在独立环境生效 | D |

## 七、联调验证点

| 验证项 | 预期 |
|---|---|
| 详情页评价区 | 有评价时展示昵称、等级、内容、时间；无评价显示「暂无评价」 |
| 自动好评 | `autoDefault=true` 且内容为空时显示「默认好评」 |
| 返图上传 | `usage=review` 上传成功，返回 `/uploads/yyyyMM/xxx.jpg`，提交评价通过校验 |
| 越权返图 | 用他人上传的 URL 提交评价 → 400/403 |
| 举报商品 | 举报不存在商品 → `TARGET_NOT_FOUND`；在售/已售/已下架商品均可举报 |
| 举报关联订单 | 关联订单不属于举报人 → 403；订单与对象不匹配 → 400 |
| 重复举报 | 同一举报人对同一对象二次提交 → 拒绝 |
| 启动检查 | 合入 ABC 后能正常启动，无 `NoUniqueBeanDefinitionException`、无 `Ambiguous mapping` |

B 侧当前不需要改动代码；上述第 1、2、3、6 项完成后，B 的商品详情自动展示评价，M07 举报也能校验商品目标。

## 八、最新状态（2026-12-14 更新）

D 已完成两轮修正，第二节列出的合并障碍全部消除：

| 提交 | 内容 |
|---|---|
| `1bdf22c` | 以 `abc@e0eab05` 为基线收敛：`OrderAdapters` 只留 `OrderPort`；根目录 `V001`/`V002` 删除；`V007` 撞号消除；`demo` 环境与 `common/` 改动全部撤回；`BusinessException`/`Page`/`Validation`/`ActorPort` 移入 `integration/abcd/support/` |
| `3414b3f` | 补回 `views/ReviewView.vue`、`views/ReportView.vue`、`api/d.js`、`d-styles.css`，路由待 A 接入 |

B 侧在临时分支做过兼容性验证（验证后已删除，未合入 `lyj`）：

| 项 | 结果 |
|---|---|
| 合并 | 零冲突，36 个文件，+988 / -4 |
| 编译 | JDK 17，202 个源文件，BUILD SUCCESS |
| 测试 | `ABCDIntegrationTest` 6 项 + `DemoProfileStartupTest` 1 项，7/7 通过 |
| Bean | 无 `NoUniqueBeanDefinitionException` |
| 路由 | 无 `Ambiguous mapping` |

**结论：代码层面 BD 已可合并，不再需要 D 修改。** 剩余事项按负责人分工：

| 事项 | 负责人 | 状态 |
|---|---|---|
| `lzy` 合入 `integration/abc` | A | 等 D 正式交付后统一合入 |
| `V008`、`V009` 执行验证 | D | D 负责验证 |
| 正式数据库迁移方案 | 组长 | 组织确认，`V007` 不通过单纯加 `IF NOT EXISTS` 解决重复迁移 |
| `m04.order.enabled` 启用策略 | C | C 负责确认 |
| 前端 `/reviews`、`/reports/new` 路由接入 | A | 需 A 改 `router/index.js`，等 D 确认后接 |

B 侧无需再改动；A 合入后 B 通过 `git merge origin/integration/abc` 同步即可。
