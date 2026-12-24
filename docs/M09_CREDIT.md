# M09 信誉分模块接入说明

需求：Sprint 2 SRS V2.7，FR-P2-09-01～05、BR-P2-09-01～04。

## 已实现

- 初始 100 分，范围 0～120；好评 +2、中评 0、差评 -5，7 天超时默认好评 +1。
- 用户行锁与 `(source_type,ref_id)` 唯一约束保证重复评价/举报仅计分一次；同举报更改已计分裁决返回 PENALTY_CONFLICT。
- 中评和达到上下限时实际变化为 0 的事件也记录流水。delta 为实际变化，requested_delta 为规则权重，balance 为当时余额。
- 评价事件同步加入原评价事务，默认好评同样计分。信用更新失败时评价整体回滚。
- 管理员隐藏恶意评价保留原评价、原信用流水和审计记录，剔除其计分权重，从 100 分按流水 id 顺序逐次截断重放，追加 review_hidden_recalc 流水。审计失败回滚隐藏和分数。
- 隐藏后商品/用户评价列表与计数均过滤该评价，已隐藏评价仍占用原订单评价名额。
- 等级为 100～120 信用极好、60～99 信用良好、0～59 信用待观察；低于 60 在商品详情及聊天头部提示“该用户近期信用偏低，请核实后再面交”。
- 举报成立时按保存的举报类型固定扣分：no_show 恶意爽约 -10（no_show_penalty）；offsite_fraud 站外引流 / 诈骗风险 -20（violation_penalty）；false_information 虚假信息、prohibited_item 违禁物品、harassment 辱骂骚扰、trade_dispute 交易纠纷和 other 其他确认违规 -10（violation_penalty）。不接收客户端自定义分值。
- 评价统一使用 reason_type=review，requested_delta=1 区分超 7 天系统默认好评。新流水仅使用 review、no_show_penalty、violation_penalty、review_hidden_recalc 四种原因码；前端兼容历史原因码。
- 时间统一 Asia/Shanghai，旧流水的原始 delta/balance 保留，不随重算改写。

## 正式工程接入

保留远程 App、登录、Session、CSRF、上传和路由。没有恢复已删除的独立 demo 登录入口。

M01 的 CreditAccountService 负责 user.credit_score 读写并实现 CreditAccountPort，和 M09 使用相同 JdbcTemplate/DataSource 事务。M09 Repository 只访问 credit_score_log，review 的隐藏由 M06 ReviewModerationService 负责。

GET `/api/v1/users/{id}/credit` 返回 userId、score、label、lowCredit、warning，遵循当前 M01 安全链的登录要求；不返回邮箱和处罚明细。GET `/api/v1/users/me/credit-logs?page=1&pageSize=10` 只返回 Session 本人的流水，page 从 1 开始、pageSize 为 1～100。PUT `/api/v1/admin/reviews/{id}/hide` 请求为 `{"reason":"核查原因"}`，原因非空且不超过 500 字，由 M01 校验 Session/CSRF，再校验服务端管理员身份，成功返回重算后的信用摘要。

前端 `api/credit.js` 使用已有 Axios/Session/CSRF 封装。商品详情卖家卡片、公开主页和聊天头部嵌入 CreditBadge，个人中心新增 `/me/credit` 信誉明细页面及导航。组件刷新、错误重试及切换用户防旧请求覆盖均保留。AdminReviewHide 可由 M08 页面嵌入。

### 联调契约补充

CreditBadge 和 CreditPanel 的输入保持 `client,userId,refreshKey`；refreshKey 仍可由宿主主动增加。当前 dClient.submitReview / creditClient.hideReview 成功提交后会发出按用户 id 定位的刷新通知，使已挂载的摘要和本人明细立即重新请求；失败请求不发通知。自定义客户端可调用 `notifyCreditChanged(userId)`，不得在事务未成功时通知。

后台默认好评、另一会话处罚等无法由本浏览器直接获知的变化，采用返回页面时（focus/visibilitychange）及页面可见期间每 30 秒重新请求。隐藏标签页不定时请求，组件卸载清理监听和计时器。此方式提供最多约 30 秒的检查间隔，不承诺服务端推送。每次主动刷新个人流水会回到第一页，展示最新事件。

信誉摘要字段为 `userId,score,label,lowCredit,warning`；本人流水为 `items,total`，items 包含 `id,userId,delta,balance,requestedDelta,reasonType,refId,voided,createdAt`。普通信誉摘要和个人明细遵循当前 M01 登录权限。

公开主页 PublicReview 增加 `images`，始终为数组（无返图时 `[]`），最多 3 个本地 `/uploads/` JPEG/PNG 路径；字段白名单不放行任意数组或外部 URL。公开主页已展示返图。隐藏评价由统一 Repository 条件过滤，商品评价、主页评价以及列表计数都排除隐藏记录；不会抹去原始评价与信用流水。

举报入口兼容 `/reports/new?itemId=123` 和 `?targetType=item&targetId=123`，明确 targetId 优先；拒绝负数、小数、重复数组参数和非法类型，页面与返回目标仍使用原有安全路由规则。

## 管理员裁决接入

M08 的 AdminCreditGovernance 使用真实管理员身份、M07 的锁内举报事实及 M02/M04 的对象事实确定扣分对象与固定分值；隐藏评价的审计加入原事务。

ReportDecisionService 在举报更新为 processed 后、写裁决审计前，同事务调用 CreditService.applyReportPenalty(reportId)。商品举报扣卖家，用户举报扣目标用户，订单举报扣举报人的另一交易方。驳回不扣分且不写信誉流水。扣分失败时举报状态、商品/订单/封禁处置及审计一起回滚。重复裁决返回状态冲突，内部重试由唯一来源键保证只扣一次。24 小时合并举报沿用已有主单 ID。

## 迁移与历史回填

基础迁移是 `database/migrations/drafts/V010__m09_credit.sql`，扩展 user.credit_score、review.is_hidden/updated_at 并创建 credit_score_log。升级 V2.7 时，在此基础上执行 `database/migrations/V015__m09_credit_rules_v27.sql`，迁移历史原因码及 CHECK 约束，保留所有历史分值、delta 和 balance。不修改历史迁移，也不自动运行业务库 SQL。已有库若缺少命名的 CHECK 约束，按 migrations/README.md 核对后执行。旧举报不自动补扣或重罚。

上线前核对物理结构并备份，暂停评价、自动好评、处罚和隐藏操作，按团队流程执行 V010 并绑定 M08 适配。旧评价使用 CreditBackfillService.page(afterId) 从 0 开始、按返回游标循环，返回值不再增加即结束；每页 100 条，每条独立事务，可重试且不重复计分。回填期间持续暂停计分写入，完成后核对余额与流水再恢复。历史举报处罚须由 M08 确认权威裁决后补记。

未执行用户 campus_market 业务库迁移。回退应用时保留增量字段和流水以保全审计，不自动删除信用数据。

V010 的当前技术实现和回填顺序已有测试支持，文件仍保留在团队 drafts 目录，不代表已经获得全组编号冻结。执行前核对字段是否已经存在，禁止重放迁移。回填结束检查每个用户的有效来源唯一性、余额范围及按 requested_delta 顺序逐次截断重放的结果；只比较 SUM(delta) 不足以验证隐藏重算。保留每批游标及失败记录，从上次成功游标继续，禁止清空旧流水后重新计算。

59／60／100 分合成数据和具体准备步骤见 `database/local-test/m09/README.md`；脚本仅允许隔离库，包含匹配的订单、评价与计分流水，不只是修改一个显示分数。

## 测试

M09 的 24 项隔离服务/HTTP 用例使用测试目录中的 M09TestConfiguration 和 m09-schema.sql，测试夹具不会进入生产构件；CreditMySqlTest 以 M09_MYSQL_TEST_SERVER 显式启用，限制本机地址，在随机 m09_credit_test_<UUID> 库执行真实 V008/V010，结束只删除随机测试库。默认测试跳过 MySQL 专项不等于通过。

V2.7 的本地 V015 迁移、后端启动、真实 HTTP 裁决扣分及 24 项 MySQL 专项均已完成，具体环境、举报 ID、分数和流水见 [M09 V2.7 验收记录](M09_V27_MYSQL_ACCEPTANCE.md)。MySQL 专项现同时执行 V015。

ABCDIntegrationTest 已增加正式 Session、M01 账号适配、评价即时计分与个人流水隔离的接入测试。后端在 backend 执行 `mvn verify`，前端执行 `npm test`、`npm run test:m09` 和 `npm run build`。测试结果与独立版本的历史验收记录见 M09_TEST_RESULTS.md。
