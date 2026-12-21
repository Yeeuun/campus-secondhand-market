# Sprint 2 A 模块交付说明

当前 A 侧增量需求基线为 SRS V2.6；原 M13 拉黑、M05 消息风控及 M10 审核接入沿用已验收成果。V2.6 本轮新增 FR-P2-11-02、AC-11-2、BR-P2-11-03、BR-P2-11-04 的独立个人系统通知。M10 模型与审核队列归 E，订阅匹配归 B，订单和推荐撮合的后续联动由各负责人验证。下文 V2.4 编号保留为历史测试证据。

## V2.6 独立个人系统通知

- 数据库草案：`database/migrations/drafts/M11__user_notification_number_pending.sql`。`user_notification` 与 `conversation`、`message` 分离，`UNIQUE(user_id,type,ref_id)` 实现跨实例去重；正式迁移编号待团队协调。
- B 已确认内部接口 `com.campusmarket.m11notification.NotificationService.notifySubscriptionMatches(long sellerId,long itemId,String itemTitle,List<Long> recipientIds): int`。原单条接口继续兼容。类型固定为 `subscription_match`，源事务回滚会同步回滚通知。B 负责订阅表、管理、事务外语义扩展及发布触发，A 写入前复核账号及双向拉黑。
- REST：`GET /api/v1/notifications`、`PUT /api/v1/notifications/{id}/read`、`PUT /api/v1/notifications/read-all`。沿用 Session、CSRF、ApiResponse；读写仅按当前登录用户，越权单条已读返回 404。
- 前端消息中心新增“交易消息”“系统通知”入口，独立通知列表提供未读、分页和已读操作。`refType=item` 时仅链接现有 `/items/{id}`，售出、下架和不可见商品继续由 M02 详情权限处理，不自动创建 M05 会话。
- 事务风险：当前 `ItemService.publish` 先锁卖家用户行。若 B 在发布之后逐个调用 A 接口，较小 ID 收件人的后续加锁可能逆序。B 需在同一事务中于发布前确定收件人并将卖家和全部收件人按 ID 升序批量预锁，或与 A 协调其他事务编排。细节见 `docs/M11-personal-notification-collaboration.md`。
- H2：M11 4/4，M13 6/6，M01/M05 定向 76/76；前端 39/39，生产构建通过。真实 MySQL 测试库已备份并部署草案；真实 Session/CSRF HTTP 专项 Surefire 1/1 通过。浏览器入口、已读及下架跳转通过，浏览器分页及有会话时的视觉复验待补。截图和数据库证据见 `docs/M11-V2.6-mysql-acceptance.md`。B 的真实订阅匹配仍待验收。

## 接口与行为

| 接口 | 契约 |
| --- | --- |
| POST /api/v1/blocks | Session、CSRF，`{"blockedId": 123}`。当前用户主动拉黑，重复请求幂等 |
| GET /api/v1/blocks | 返回当前用户主动拉黑的公开用户信息及时间 |
| DELETE /api/v1/blocks/{blockedId} | 仅解除当前用户主动建立的关系，重复解除幂等 |
| POST /api/v1/conversations | `{"itemId": 123}`，任意方向拉黑均拒绝 |
| POST /api/v1/conversations/{id}/messages | `{"content":"消息"}`，先验证权限、拉黑、只读及硬拦截 |
| GET /api/v1/conversations/{id}/messages | 返回历史消息、会话状态及分页信息，系统通知按接收者可见 |
| GET /api/v1/admin/ai-audits | 管理员审核队列 |
| POST /api/v1/admin/ai-audits/{id}/review | 管理员提交 decision（confirmed / dismissed）和 reason |

写请求沿用 Session、CSRF、ApiResponse 和统一异常。拉黑提示为“对方或您已设置屏蔽，无法继续交互”。拉黑静默，公开主页和商品详情仍可浏览。双向拉黑须双方分别解除；会话只读原因还包括账号封禁、商品下架等。合法系统通知及历史消息保留。

## Java 接口与事务

- `BlockService.isEitherBlocked(long, long)`、`hasBlocked(long, long)`。
- `blockedRelations(long, Collection<Long>)` 和 `activelyBlocked(long, Collection<Long>)` 返回命中目标 ID 集合。
- 全局锁顺序为商品 → 订单 → 用户 → 会话 → 消息。写操作按既有顺序预锁，同类用户按 ID 升序。取得双方用户行锁后检查拉黑关系。禁止先锁会话再锁用户。
- C 在新下单及接受 pending_confirm 的同一事务内，先锁商品和订单，再锁双方用户，检查关系后变更状态。已有订单取消、拒绝、完成及查看遵循原状态规则。B 在推荐、双向撮合及降级结果中批量过滤。联动验证待 B/C 负责人确认。
- `AiAuditIntake.submit(Target.conversation, conversationId, sourceKey, redactedText, List.of())` 在消息事务内调用。sourceKey 为 `m05:{conversationId}:{messageId}`。M10 在提交后异步处理，回滚不送审。
- 高风险审核入库后发布 `ConversationRiskDetected`。M05 在独立事务锁会话，为双方各写一条幂等提示。风险提醒不会自动禁言、封号或改变订单。
- M10 不保证事件可靠投递，重复 sourceKey 不补发。事件丢失和补偿由 E 跟进。

## 服务端配置

| 配置 | 当前默认值 | 说明 |
| --- | --- | --- |
| m05.risk.enabled | false | 完成迁移及配置确认后启用 |
| m05.risk.threshold | 3 | 同发送者、同会话软风险次数 |
| m05.risk.window-seconds | 60 | 包含两端点的统计窗口 |
| m05.risk.context-messages | 5 | 最近普通消息条数 |
| m05.risk.context-characters | 1200 | Unicode 字符上限 |
| m05.risk.cooldown-seconds | 300 | 会话级冷却 |
| m10.local-model.mode | success | 本地模拟，支持 failure 和 timeout |

V2.4 的 BR-P2-10-03、BR-P2-10-04 确认 5 条上下文、60 秒 3 次和 300 秒冷却的默认值，服务端仍支持配置。1200 字符为实现的长度保护值。词表位于 content-risk-rules.json，复用 ContactPolicy 和 ContentRiskPolicy。上下文仅取普通消息，排除系统通知及持久化风险提示；硬拦截消息不入库。处理邮箱、电话、联系方式和凭证，调用方可提供已知真实姓名。当前发送路径无可信真实姓名字段，昵称不作为真实姓名。自由文本脱敏存在识别边界，外部模型接入前需重新评估。

## V2.4 追踪核对

第 8 章以 TC-P2-10-*、TC-P2-13-* 归集用例。下表沿用该范围，具体执行标识见 Excel 导入表。

| 需求 | 实现及证据 |
| --- | --- |
| FR-P2-10-04、BR-P2-10-04 | 同会话同发送者 60 秒内累计 3 次软命中；单次输入显示本地黄条，普通消息不计数。历史 MySQL 批次及 V2.4 H2 定向测试覆盖窗口、单次、普通高频和发送者隔离 |
| BR-P2-10-03 | 最近 5 条普通消息，过滤通知及风险提示；硬拦截不保存。长消息按字符预算截取，保留各条顺序。H2 长上下文与历史真实 MySQL 脱敏专项通过 |
| BR-P2-10-05 | 双方持久化中性黄色提示，刷新保留。既有 MySQL 及浏览器证据通过；本轮修正未读计数，H2 定向验证通过 |
| BR-P2-10-06 | 300 秒会话级冷却只限制送审；本地提示与硬拦截继续生效。H2 和前端定向验证通过 |
| BR-P2-10-01、02 | 审核只作辅助，失败或 8 秒超时降级。既有真实 HTTP/MySQL 模拟失败与超时测试通过 |
| FR-P2-13-01 ~ 03 | 拉黑、解除、双向限制及历史保留，沿用 M13 69/69 和人工 UI 验收；B/C 联动仍由对应负责人验证 |

本阶段使用 LocalAuditModel 完成接口、成功及降级联调。后续真实 DeepSeek 文本语义验收结果见文末“M10 真实模型交付”。

## 部署顺序

1. 核对团队正式迁移历史、目标库结构及备份。M13 草案为 database/migrations/drafts/M13__user_block_number_pending.sql，M05 草案为同目录 M05__message_risk_number_pending.sql。两者正式编号待团队确认。
2. 确认 V011__m10_ai_audit_record.sql 未部署时才按团队迁移流程执行。M13 依赖 user，M05 风控事件表依赖 conversation、message。核对联合主键、反向索引、自拉黑约束、事件唯一键和外键。
3. 部署兼容代码，确认 Session、CSRF、上传目录与邮件配置。先保持 m05.risk.enabled=false，再在获授权的环境启用并检查高风险提醒及审核队列。模拟模型不调用外部服务。
4. 回退时保留审核及拉黑数据，先评估代码与表结构兼容性。不要直接删除审核表或重复执行建表脚本。

## 验收与缺陷记录

真实 MySQL M13 69/69、M05/M10 HTTP 44/44、SQL 专项 5/5、Java 专项 1/1 通过。H2 定向 58/58、历史前端 33/33、生产构建和 M13 人工 UI 验收通过。各证据范围见 M05-M10-mysql-acceptance.md 和 M13-V2.3-acceptance-plan.md。Excel 导入表保留原用例标识和证据来源，前端仅有历史汇总结果。

| 问题 | 处理及验证 |
| --- | --- |
| 拉黑和举报按钮尺寸及悬停样式不一致 | 统一 76×34px、13px/400、16px 图标；浏览器实测与人工复验通过 |
| 普通系统通知视觉过重 | 改为居中灰色纯文本、12px、18px 行高，连续提示时间合并；人工复验通过 |
| M10 接入可能重复提交后调度 | M05 在原事务提交给 M10，由 M10 负责提交后调度；回滚及重复事件专项通过 |
| MySQL 客户端字符集不匹配 | 专项命令指定 utf8mb4 后 5/5 通过 |

## 集成状态

2026-12-18 Fetch 后，upstream/zc 为 1ca9e17，本地 853e455 领先 2 个提交。M10 文件与 upstream/wyw-e-admin 的 1ed255d 一致，文件引入未包含该提交的祖先关系。integration/abc 为 87193c3，integration/ab 为 588da1e，lzy 为 78b3546；integration/abc 和 lzy 尚不包含 1ed255d。

交付前由团队确认公共基线和迁移编号。合并时先核对文件内容及三方差异，已相同的 M10 文件无需再次覆盖。保留 M13/M05 修改，按团队流程集成并由 B/C/E 验证各自边界。

三方合并预演中，zc 与 E 的 1ed255d 无文本冲突，M10 后端、V011 和接入说明与该提交一致。E 提交尚未进入 zc 的祖先链，M10 文件由 853e455 引入，归属 E。zc 与 lzy 的 78b3546 预演出现 ProfileSidebar.vue、MessagesView.vue、PublicProfileView.vue 内容冲突。需团队确认集成顺序并人工保留双方页面改动后再验证。预演未改变任何分支。

本次 Fetch 可见的迁移目录中，M13、M05 仍位于 drafts，V011 已列入正式迁移目录。M05 额外持久化表为 m05_risk_event，含事件键、会话与消息 ID、时间及索引，需统一确认正式编号和表设计。M13 的 user_block 同样待团队协调编号。

Excel 表按现存 HTTP 结果、Surefire 报告及历史验收汇总整理。历史前端只保留汇总，不能还原每个用例的原始结果。导出脚本会过滤原始响应中的账号数据。

## A/C 集成与聊天头部交付

已合入 C 的 M14 和 M04 拉黑适配，保留 M05、M09、M11、M13 功能。详细证据见 [A/C 联调报告](../../docs/Sprint2-AC-integration.md) 与 [验收记录](../../docs/Sprint2-A-acceptance-cases.csv)。

聊天头部使用 `CreditBadge compact`，个人信誉页和商品详情继续使用默认展示。前端 52/52、生产构建通过。正常信用、59 分警告、拉黑只读及 375px 窄屏均已完成浏览器与人工验收。后端沿用此前定向及真实 MySQL 证据。

## A/E 联调

详见 [A/E 联调报告](../../docs/Sprint2-AE-integration.md)。已合并 E 的 d76959e，独立测试库备份后部署 V013。合并后后端定向 71/71、真实 MySQL HTTP 3/3、前端 55/55 和生产构建通过。M10 使用 LocalAuditModel 验证失败补发，M14 的真实 DeepSeek 验收单独记录。

## M10 真实模型交付

详见 [M10 DeepSeek 接入与验收](../../docs/M10-DeepSeek-integration.md)。默认保留 LocalAuditModel，服务端启用 `m10-deepseek` Profile 并设置 `M10_DEEPSEEK_API_KEY` 后，M10 使用共享网关的独立路由。2026-12-21 在独立 MySQL 测试库完成真实 HTTP 专项 1/1，通过两次真实模型请求验证高风险提示和正常语境。超时降级使用模拟网关验证，图片语义识别尚未进行真实模型验收。M10 密钥仅由服务端环境变量注入。
