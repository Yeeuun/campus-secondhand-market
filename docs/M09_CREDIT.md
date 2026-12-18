# M09 信誉分模块交付与接入

基线：`lzy`（`b7f519a`），需求：`Campus_Secondhand_Sprint2_SRS_V2.3.docx` 的 4.1、5.1、6.2 节。本次只实现 M09 及其必要的 M06 评价事件、隐藏标记接点，不实现 M10～M14，也不补写账号、商品、聊天、管理员模块。

## 行为与计分口径

- 注册用户数据库默认 100 分，范围 0～120。普通好评 +2，中评 0，差评 -5；超过 7 天的系统默认好评 +1。中评及到达上下限后实际变化为 0 的事件也保留流水。
- 管理员已确认生效的恶意爽约裁决 `no_show`、虚假信息/站外引流裁决 `violation` 扣 10～20 分。具体扣分由 M08 裁决提供，M09 校验范围，不从自由文本猜测处罚，也不提供任意扣分 REST 接口。
- 文档未指定等级分段，本模块采用：100～120「信用极好」、80～99「信用良好」、0～79「信用待观察」。低于 60 分时返回原文提示「该用户近期信用偏低，请核实后再面交」。如团队确定其他分段，集中修改 `CreditSummary.of`。
- `delta` 是实际余额变化，`requested_delta` 是规则权重。如 119 分收到好评，流水 delta=1、requested_delta=2、balance=120。
- 同一评价或举报只计分一次，唯一键为 `(source_type, ref_id)`；举报跨处罚类型仍只允许一次。用户行锁串行化同一用户的计分；重复插入由唯一约束仲裁，避免对不存在的来源键先加 MySQL 间隙锁。
- 评价和默认好评使用同步 Spring 事件，和评价插入在同一事务中，计分失败评价也回滚。管理员隐藏、信用更新、重算流水和 audit_log 同事务完成，审计失败全部回滚。
- 隐藏保留原评价及原流水，将该评价流水标为 `is_void`，公开商品/用户评价列表和计数均过滤隐藏评价；已隐藏评价仍占用原订单评价名额，不允许重新评价。
- 重算从 100 分出发，按计分事件提交顺序（流水 id）重放未作废的规则权重，逐次限制在 0～120，并追加 `hidden_recalculation` 流水；已有重算流水不再次参加计算。不能直接逆加原权重：例如 12 次好评达到 120，再收到差评变 115，隐藏第一条好评后仍应是 115。
- 流水记录原交易时的余额，重算时不改写旧 delta/balance。隐藏评价的流水保留并标注权重已剔除。
- 时间使用共享 `Clock`（Asia/Shanghai）。初始化 100 分是账户初始值，不产生虚构的信用变动记录。

## REST 契约

沿用 `ApiResponse {code,message,data}`、`Page {items,total}`。

| 接口 | 权限与行为 |
|---|---|
| `GET /api/v1/users/{id}/credit` | 公开信誉摘要：`userId, score, label, lowCredit, warning`；不存在用户 404，不返回邮箱或处罚明细 |
| `GET /api/v1/users/me/credit-logs?page=1&pageSize=10` | 登录用户自身流水；服务端从 Session 取身份，不接受他人 userId；page≥1、pageSize 1～100，最新事件优先 |
| `PUT /api/v1/admin/reviews/{id}/hide` | 登录、CSRF、服务端管理员角色；请求 `{"reason":"核实为广告"}`，原因非空且不超过 500 字；重复隐藏不重复审计/计分；成功返回被评价人信誉摘要 |

信誉明细包含 `id,userId,delta,balance,requestedDelta,reasonType,refId,voided,createdAt`。隐藏请求拒绝未约定 JSON 字段。普通用户访问隐藏接口 403，未登录访问自身流水/隐藏接口 401。

## 与其他模块的 Service 接口

生产代码的 `JdbcCreditRepository` 只访问 `credit_score_log`。M01/M08 尚为 lzy 骨架，本次提供可替换端口，未绑定时明确返回 503 `CREDIT_ADAPTER_REQUIRED`，不以演示账号或跨模块 SQL 代替真实权限。

| 所属模块 | 接入要求 |
|---|---|
| M01 | 实现 `CreditAccountPort`：`score` 查询、`lockScore` 对 user 行 `SELECT ... FOR UPDATE`、`saveScore` 写 credit_score。注册使用字段默认 100。不存在用户返回 404。三个方法和调用方共享 DataSource/事务，不用 REQUIRES_NEW |
| M08 | 实现 `CreditGovernancePort.requireAdmin`，从服务端账号权限判断角色；`auditReviewHidden` 用 M08 原有 audit_log 字段契约写审计，异常必须抛出以回滚 |
| M07/M08 | `lockConfirmedPenalty(reportId)` 锁定生效裁决，由归属模块服务解析真实被举报方（item/order 应通过 M02/M04 服务解析），返回 userId、no_show/violation、10～20 扣分。pending/rejected、普通纠纷和非上述违规不提供有效裁决 |
| M08 | 举报裁决、处罚审计后，在同一事务调用 `CreditService.applyReportPenalty(reportId)`；重复调用幂等，试图更改已计分裁决返回 PENALTY_CONFLICT。不能将浏览器 userId/分值直接传入计分 |
| M06 | 已接入同步 `Review` 创建事件；`ReviewModerationService` 负责隐藏 review，M09 不直接修改 M06 表 |

接口 Bean 使用 `@ConditionalOnMissingBean`，宿主提供对应实现即可替换。demo/test Profile 下的 JDBC 适配仅查询本地夹具表。`demo_credit_penalty` 和 `demo_credit_admin` **不是生产实体或迁移**，它们只模拟尚未接入的权威裁决与角色。

## 前端接入

`frontend/src/d-module.js` 导出 `createDClient`、`CreditBadge`、`CreditPanel`、`AdminReviewHide` 和独立作用域样式。客户端继续使用共享 Session Cookie，写请求携带宿主提供的 CSRF Token。

```vue
<!-- M02 商品详情卖家卡片 / M01 对方公开主页 / M05 聊天头部 -->
<CreditBadge :client="client" :user-id="sellerOrPeerId" :refresh-key="refresh" />
<!-- 个人中心：userId 必须为当前登录用户，接口始终只返回 Session 本人明细 -->
<CreditPanel :client="client" :user-id="currentUserId" :refresh-key="refresh" />
<!-- M08 已核实恶意评价的管理操作区域；后端仍独立校验角色和 CSRF -->
<AdminReviewHide :client="client" :review-id="reviewId" @hidden="refresh++" />
```

低于 60 分的警示由 `CreditBadge` 一并呈现，适用于商品详情和聊天头部。宿主切换账号/用户时传入新 userId，组件立即清空旧数据，并阻止旧请求覆盖新页面；网络失败显示重试，不显示伪造的默认分数。

`lzy` 没有实际商品详情、公开主页或聊天页面，因此本次没有创建这些其他模块页面。当前演示的「商品评价」「收到的评价」展示信誉；「我的信誉分」展示个人明细。演示账号 4 提供隐藏操作入口，服务端权限来自 demo_credit_admin，不信任前端账号判断；正式管理员页面需嵌入上述组件。

## 数据库迁移与旧评价回填

追加 `database/migrations/V003__m09_credit.sql`，不改已共享 V001/V002，也不自动执行生产 SQL。脚本扩展 user.credit_score、review.is_hidden/updated_at，新建 credit_score_log（来源唯一键、用户索引、余额检查及用户外键）。audit_log 由 M08 继续管理，适配其已有物理字段。

上线步骤：

1. 在目标库确认物理表名、现有字段及 V001/V002 状态，备份后暂停评价写入、默认好评任务和信誉处罚。
2. 只执行一次 V003，绑定 M01/M08 的生产 Service 适配，确认共享同一事务管理器。不要把本地 H2 夹具脚本用在 MySQL 业务库。
3. 对 Sprint 1 已有评价，调用维护服务 `CreditBackfillService.page(afterId)`，首次传 0，后续传上次返回的 id，返回值未变化时结束。每页 100 条、按原评价 id 顺序，每条独立事务；可从已处理游标继续，也可从 0 重试，不重复计分。现有生效举报的信誉裁决由 M08 确认后逐条调用 applyReportPenalty。
4. 回填期间持续暂停所有计分写入和隐藏操作，保证历史顺序；完成前不要开放信誉展示与隐藏。核对分数/流水后恢复业务。回填不会在启动时自动扫描真实用户数据。

本地 H2 演示保留已有记录并增量补字段；如果已有旧评价，也须按上面步骤显式回填。MySQL 迁移尚未应用到用户的 campus_market 业务库。

回退：先暂停信誉/评价写入并回退应用版本，保留增量字段和流水以保全审计数据。若确需删除新增结构，先备份信用流水/隐藏标记、审计和分数，由 DBA 确认后另行执行反向变更；没有提供会自动删除真实信用数据的回退脚本。

## 验证方式与需求追踪

| 需求 | 自动化验证 |
|---|---|
| FR-P2-09-01、AC-09-1 | 初始 100、0/120 截断、8 个等级/低分边界 |
| FR-P2-09-02 | 好/中/差计分、超时默认好评 +1、评价插入与计分失败回滚 |
| FR-P2-09-03、BR-P2-09-01 | 生效裁决、非法范围/原因、pending 拦截、同举报 8 并发只扣一次、修改已计分裁决冲突 |
| FR-P2-09-04、AC-09-2/3、BR-P2-09-02 | 公开摘要、自身流水隔离/分页、Badge 低信用提示、浏览器信誉明细流程；宿主正式页面按上述接点联调 |
| FR-P2-09-05 | 上下限历史重放、隐藏后列表/计数过滤、8 并发隐藏幂等、CSRF/角色拦截、审计失败全回滚 |
| BR-P2-09-01 | 同评价 8 并发重试只有一条流水、不同用户并发新来源互不覆盖、旧数据回填断点与幂等 |

后端：在 backend 执行 `mvn verify`。`CreditIntegrationTest` 使用隔离 H2；原评价、举报、演示及框架用例一并回归。Windows 沙箱若阻止 Mockito 动态 attach，可在 Maven 测试 JVM 的 argLine 预载本地 byte-buddy-agent；本次验证使用了此方式。

真实 MySQL：显式设置 `M09_MYSQL_TEST_SERVER=jdbc:mysql://127.0.0.1:端口/`、`M09_MYSQL_TEST_USER`、`M09_MYSQL_TEST_PASSWORD`，执行 `mvn -Dtest=CreditMySqlTest test`。只允许本机无库名地址，测试创建随机 `m09_credit_test_<UUID>` 库，执行真实 V001/V002/V003，使用 REPEATABLE READ，结束后只删除该随机测试库。默认回归跳过此专用测试，跳过不代表 MySQL 验收。

前端：在 frontend 执行 `npm test`、`npm run build`。后端打包后执行 `npx playwright test --config playwright.m09.config.js`；该配置自行启动内存 H2 后端（18089）和前端（15179），验证评价扣分、本人明细、管理员隐藏、分数恢复与移动端布局，不复用其他运行中的服务。可用 BROWSER_PATH 指定本机浏览器。

本次验收记录见 [M09_TEST_RESULTS.md](M09_TEST_RESULTS.md)。
