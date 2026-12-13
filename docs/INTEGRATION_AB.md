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
