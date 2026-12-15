# A/B 第一阶段集成记录

本记录对应本地 `integration/ab`：以 A 的 V1.3 `upstream/zc` 为基线合并 B 的 `upstream/lyj`。这是公共工程整合，不代表真实数据库、订单、评价或管理员联调已经验收。

## 身份与请求

- B 的 `com.campusmarket.m02item.support.CurrentUser` 委托 `CurrentUserService`。用户 ID、实时角色和账号状态以 A 数据库查询为准，不采信请求参数或旧 Session role。
- A 的 Axios 客户端 `frontend/src/api/m01/http.js` 是唯一认证请求封装。B 的 `frontend/src/api/m02/index.js` 直接复用它并解包 `{code,message,data}`；Cookie、CSRF、401/403 处理沿用 A，不从页面 meta 或 localStorage 读取 CSRF。
- `m02.dev-auth` 在团队 `application.yml` 明确为 `false`。Vite 配置没有 debug header、身份模拟中间件或 mock 用户。
- B 最新页面位于 `frontend/src/views/items/`、`src/components/items/`，API 位于 `src/api/m02/`；页面自带 scoped CSS，沿用 A 的 `package.json` 与 `package-lock.json`，不引入 Tailwind。
- 前端统一 `127.0.0.1:5173`，代理 `/api`、`/uploads` 到 `127.0.0.1:8080`。

## A/B Java 边界

- `integration.ab.M02ItemMessagingAdapter` 实现 A 的 `ItemMessagingQuery`，其 `find` 与 `lock` 读取 B `ItemRepository` 的真实商品行；`lock` 使用 `findByIdForUpdate`，与 B 商品状态修改锁定同一商品行。
- `M01ToM02Adapters.ProfileItems` 通过 `ItemService.listBySeller` 为 A 公开主页提供真实在售／已售商品卡片；`SellerProfileAdapter` 通过 A `UserDirectoryService` 提供 B 商品详情中的头像和昵称。
- `MessageItemAccessAdapter` 委托 A 的 `ConversationEligibilityService.isParticipant(itemId,userId)`，以 B 商品适配器返回的真实卖家 ID 绑定现存 M05 会话参与者查询。B 对 `sold` 详情可叠加此权限；不会放宽为所有登录用户。V1.4 卖家自主下架和管理员违规下架的区分仍由 B 在详情服务中执行。
- B 的 `ConversationPort.markReadOnlyByItem` 接入适配器不写入永久只读状态；M05 在普通发消息时重新读取商品和账号状态，确保下架／封禁由服务端即时限制。内部合法 `system_notice` 规则保持 A 的实现。

## 上传统一入口

默认只有 A 的 `POST /api/v1/uploads` Controller 注册：`avatar` 继续走 A 的归属校验与 2 MiB 解码重编码；`item`、`review` 通过公共 `UploadStorage` 边界委托 B `UploadService`，沿用 JPEG/PNG、5 MiB 校验和原相对 URL。三个用途使用 `${UPLOAD_DIR:./uploads}` 同一存储根和静态资源映射。B Controller 保留在 `m02-standalone` profile，避免集成运行重复映射。商品／评价图片数量仍由对应业务模块验证。

## 页面与路由

- B 商品列表、详情、发布、我的发布、收藏页面保留；A 登录、个人中心、公开主页、消息、订单页面保留。
- 详情咨询使用真实 ID 跳转 `/messages?itemId={id}`；聊天商品卡跳转 `/items/{itemId}`；卖家资料链接为 `/profiles/{sellerId}`；个人中心可进入 `/my/items` 与 `/my/favorites`。
- C 下单和 D 举报组件尚未接入，现有入口明确落到待接入页面；不得当作真实订单／举报功能。
- E 分类尚无真实接口，当前不提供假生产分类服务；需要发布验收时由团队提供受限测试适配器。

## 数据迁移与后续验收

B 的 `7676c1a` 将商品迁移移入 `database/migrations/drafts/V003__m02_m03_item.sql`，与 A 的 V003 草案仍有编号冲突；A 的 V001–V005 仍为草案。联调库建议使用 `campus_market_ab_dev`，由团队先冻结统一版本号并按依赖顺序执行；本次不运行 SQL。B 同提交新增 `_zc_backend.zip`，代码和配置均未引用；本次未查看其内容，集成和启动不依赖它。

下一阶段需用隔离 MySQL 数据验证真实登录、商品详情访问、咨询、卖家状态变化、A 公开主页商品、上传三种 usage，以及 C 订单／D 评价／E 分类与管理员权限。编译或页面构建通过不等于跨模块验收通过。

## A/B 接口契约核对（V1.4）

1. **B 当前用户**：`com.campusmarket.m02item.support.CurrentUser.requireUserId(HttpSession ignored)` 委托 A `CurrentUserService.requireCurrentUserId()`；`isAdmin(Long userId,HttpSession ignored)` 比对 A 从数据库实时取得的 userId、role，账号状态由 A `requireCurrentIdentity()` 校验。两个方法的 Session 参数只是兼容 B 旧签名，不从它读取身份。后续 B 维护业务授权，A 维护认证、角色与状态；旧预览 Session 常量不应被正式业务使用。
2. **认证错误**：未登录或会话失效为 HTTP 401、`SESSION_EXPIRED`、`{"code":"SESSION_EXPIRED","message":"请先登录","data":null}`；Spring Security 权限拒绝为 HTTP 403、`FORBIDDEN`、`{"code":"FORBIDDEN","message":"请求被拒绝，请检查权限或刷新 CSRF 令牌","data":null}`；CSRF 拒绝为 HTTP 403、`CSRF_INVALID`，同一通用提示。A `requireAdmin()` 的普通用户拒绝也为 403 `FORBIDDEN`，文案是“需要管理员权限”。封禁账号另为 403 `ACCOUNT_BANNED`，文案是“账号已被封禁”。
3. **上传 Java 边界**：集成模式注册 `com.campusmarket.m01auth.controller.UploadController.upload(MultipartFile file,String usage)`，返回 `ResponseEntity<ApiResponse<Map<String,String>>>`。`avatar` 调 A `AvatarService.upload(long owner,MultipartFile file,String usage): String`；`item/review` 通过 `ObjectProvider<com.campusmarket.common.UploadStorage>` 调用 `store(MultipartFile file,String usage): String`。当前实现类为 `com.campusmarket.m02item.service.UploadService`，其 `public String store(MultipartFile file,String usage)` 覆盖该接口。
4. **B 上传入口与配置**：`com.campusmarket.m02item.controller.UploadController` 保留，仅在 `m02-standalone` profile 注册；A Controller 在非该 profile 注册，避免 `/api/v1/uploads` 重复映射。`com.campusmarket.m02item.support.UploadWebConfig` 无 profile 限定，在集成模式也启用，提供 `/uploads/**` 静态映射与单文件 5 MiB、单请求 60 MiB 的 Servlet multipart 配置。A 头像额外执行自身的 2 MiB 与归属校验，B 服务负责 item/review 的文件校验和存储。
5. **上传响应与前端取值**：三个 usage 都返回 HTTP 201、`{"code":"OK","message":"操作成功","data":{"url":"/uploads/...","usage":"avatar|item|review"}}`。A `src/api/m01/index.js` 的 `uploadAvatar(file)` 返回 `response.data.data` 对象，使用 `.url`；B `src/api/m02/index.js` 的 `uploadImage(file,usage)` 直接返回 `response.data.data.url` 字符串。两者均复用 A Axios 的 Cookie 与 CSRF。
6. **会话资格 Java 边界**：`com.campusmarket.m05message.service.ConversationEligibilityService.hasPriorConversation(long itemId,long buyerId,long sellerId): boolean` 与 `isParticipant(long itemId,long userId): boolean`。前者校验真实商品卖家和精确会话三元组，后者绑定商品真实卖家检查当前参与者。B 应以 A `CurrentUserService.requireCurrentUserId()` 取得 viewerId，再调用 `eligibility.isParticipant(itemId,viewerId)`；C 使用真实订单/商品事实调用精确三元组方法。当前没有 HTTP 查询接口。若 B 前端需要知道当前商品是否有既有会话，建议由 A 增加 `GET /api/v1/conversations/by-item/{itemId}/me`，仅从 Session 取身份，返回 `ApiResponse<{hasConversation:boolean}>`；不接受 userId 参数，不在本轮实现。卖家可能有多个买家会话，因此最小响应先不返回单个 conversationId。
7. **V1.4 下架基础详情**：SRS 尚未明确“基础详情”的最终字段白名单和评价展示边界；B 应等待产品确认后冻结 DTO。卖家自主下架与管理员违规下架必须区分，不得仅凭会话关系放开后者。
8. **迁移草案**：当前 `database/migrations/drafts/` 为 `V001__m01_auth.sql`、`V002__m05_messages.sql`、`V003__m01_bio.sql`、`V003__m02_m03_item.sql`、`V004__m05_system_notice.sql`、`V005__m01_m05_timestamps.sql`。V003 已实际重号；当前目录只有一份 V004，尚无已证实的 V004 文件冲突，但该编号未冻结，需与 C 的后续迁移编号一起协调。本轮不重命名或执行 SQL。

`MessageService.reason()` 在双方账号恢复 active 后，仅将 `off_shelf` 和未知商品状态判为只读；`sold` 属于允许普通消息的状态。因此解封后商品仍为 sold 时，已有合法会话可恢复发送。`OrderNoticeService` 的内部合法通知不受普通消息只读规则限制。

推送审计：B 的 `7676c1a` 提交在 Git 历史中包含 `_zc_backend.zip`，即使集成合并后的当前文件树已排除该文件，推送 `integration/ab` 仍会传播该历史对象。必须先与 B 协调可审查的处理方式；本地不擅自重写共享历史。
