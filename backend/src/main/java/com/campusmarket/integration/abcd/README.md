# D 在最新 ABC 基线上的接入

本轮合并 Yeeuun 仓库 `integration/abc` 的 e0eab05。当前 origin 指向个人仓库且没有 integration/abc，因此使用同一团队仓库的 team/integration/abc，不改远端配置。

## 差异边界

相对 e0eab05，仅保留 M06、M07、integration/abcd（含同路径测试）及 drafts/V008、V009。公共包、启动类、A/B/C、前端、POM、配置和原有测试全部采用 ABC 原版。D 所需的异常、分页、参数验证和身份接口放在 integration/abcd/support，不覆盖 common。

OrderAdapters 只有 reviewOrders 一个 Bean。OrderItemPort、OrderConversationPort、OrderClosePort、OrderQueryPort 均由 C 的 M02OrderItemAdapter、M02OrderCollaborationAdapter、M05OrderConversationAdapter 提供，不用 Primary 掩盖重复订单 Bean。

ABC 的 AccountStatusPort、PendingTradeQueryPort、ItemSnapshot.coverUrl、商品恢复结果及管理员取消适配均保留。D 通过 C 的 findOrderFactForUpdate 取得订单事实，在调用方事务内锁定订单。

移除上一版 DemoController 及其上传、静态图片、演示 Session 路由，避免与 A 默认上传入口和安全链冲突。demo profile 也由 ABC 原有组件处理；不再提供上一版 D 独立演示或其前端页面。

## 上传与评价

A 的 UploadController 和 B 的 UploadService 原样保留。ReviewUploadStorage 是集成层的共享上传装饰器，委托 B 校验/存储图片，仅为 usage=review 记录当前 A 登录用户、用途和 URL。Primary 仅用于选择上传装饰器，与订单端口无关。

ImagePort 通过集成层 UploadRecords 查询 V009 的 upload_record，拒绝他人、错误用途及无记录图片。提交返图前必须应用 V009；记录失败时上传请求失败，不绕过归属检查。历史文件不推定归属。图片 URL 支持月份路径。

D 的控制器共用 A 的 Session、账号状态与 CSRF 安全链。D 业务异常仅在 D 控制器范围内适配；B 的上传错误通过集成层映射回 A 上传入口。个人主页评价为可选区，D 表未就绪时降级为未接入，不影响 A/B 数据模型。

## 迁移

- 根目录重复的 V001__d_review_report.sql 已移除，D 建表只保留 drafts/V008。
- 根目录 V002__d_shared_foreign_keys.sql 已撤出执行目录。指向 item/trade_order/user 的跨模块外键必须经 A 评审，当前 V008/V009 不添加这些外键。
- 移除上一版 drafts/V007__m04_order.sql，采用 ABC 原版 drafts/V007__m04_trade_order.sql，只有一个 V007。
- 新建联调库先按 ABC 的 V001–V007，再评审/执行 V008 和 V009。已有库按当前表结构制定增量，不能重放建表。本轮没有执行真实数据库迁移。
- V009 元数据归属仍需 A 确认；当前只由集成层维护，不读写 A/B 的业务表。

## 自动好评边界

ABC 的 C 模块当前没有已完成订单分页扫描接口。为保持 C 原样，D 定义 CompletedOrderQueryPort 等待 C 提供实现；未接入时 overdueIds 明确返回 ORDER_SCAN_ADAPTER_REQUIRED，绝不直接查询 trade_order 或假装扫描成功。

ReviewScheduler 仅在显式 d.scheduler.enabled=true 时注册，默认关闭。C 提供 CompletedOrderQueryPort 且迁移完成后才可开启。已知订单的 fillOverdue 仍通过真实 C 订单事实执行，7 天期限、双向默认好评和幂等在集成测试中验证。D 将 A 注入的 Clock 转为 Asia/Shanghai，不改 A 的时钟 Bean。

## 验证结果

- 重点后端回归 29 项通过：D 集成 6 项、demo 启动 1 项，及 ABC 现有账户封禁适配、订单适配、会话适配、上传存储和路径测试。
- 默认测试上下文、M04 启用和 test+demo 均可启动。启用 M04 时四类订单端口各恰好一个，OrderApplicationService 可正常构造。
- 前端保留 ABC 原版，27 项测试通过，生产构建成功；后端可运行 JAR 打包成功。
- 完整后端回归首次执行 160 项，4 项失败、51 项按条件跳过。用未修改的 e0eab05 导出的 ABC 单独执行相关 26 项，以下相同的 4 个用例也失败：
  - IdentityIntegrationTest.selfAndPublicHttpProfilesAndPatchBoundaries
  - IdentityIntegrationTest.bioIsPersistentPublicAndLimitedByUnicodeCodePoints
  - M01IntegrationTest.patchWhitelistAndPublicPrivacy
  - M01IntegrationTest.avatarUploadOwnershipAndStaticRead
- 前三项与 ABC 的 A 测试夹具缺少 B 表有关；上传用例在 ABC 中于大小校验处收到 500，在接入 D 后会更早因 A 夹具没有 V009 的上传记录表收到 503。新的 D 集成夹具包含 B/C/D/V009，并单独验证成功上传及归属校验。未修改 A 的测试或公共 schema 来隐藏这些结果。
- 未执行真实 MySQL/SMTP 验收，也不宣称完整后端回归全绿。前端、E 模块及全局迁移定版继续由原负责人处理。
