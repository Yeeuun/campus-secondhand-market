# Sprint 2 A/B 联调记录

2026-12-23，基线为本地 zc 合并提交 `baf17b68b8df8093c334ca06101507f2ea0c3204`，包含 B 的 `5388713eaa1d57acab1811576a11e1e881d64245`。本轮没有推送。测试使用独立库 `campus_market_cross_test`、合成账号、真实 HTTP、Session、CSRF 和 MySQL。未操作 `campus_market`。

## A/E 指定记录的只读核对

会话 30、`sourceKey=m05:30:143` 对应 `ai_audit_record.id=18`、`target_id=30`、`status=success`、`risk_level=high`、`risk_delivery_due_at=NULL`。风险 `system_notice` 按收件人分组，71 和 72 各 1 条。没有查询或记录正文。此前 zc 的补发专项通过，不把该结果记为 E 的 `429063a` 版本单独验收。

## 独立库迁移

迁移前确认 `keyword_subscription`、`wanted_post` 均不存在。已有 `user_notification`、`conversation`、`user_block`，商品 72 条、个人通知 56 条。使用 `campus-test` login-path 备份独立库，备份文件保存在已忽略的 `database/backups/campus_market_cross_test_before_AB_20261223_193019.sql`，大小 108338 字节。

仅对该独立库按顺序执行 `database/migrations/V017__m02_m03_item.sql`、`V018__m03_keyword_subscription.sql`、`V014__m11_wanted_post.sql`、`V019__m11_wanted_condition_expectation.sql`（本篇记录当时用的是 `drafts/` 下的同内容草案，2026-12-24 已按团队号段迁入正式目录并删除草案）。执行后两表及 `wanted_post.condition_expectation` 均存在。仓库没有 Flyway 历史表，正式编号见 `docs/DATABASE_ACCESS.md`。测试未清空原有数据。

## 验收结果

| 项目 | 结果 | 证据 |
| --- | --- | --- |
| 订阅新增、列表、删除 | 通过 | `NotificationMySqlHttpAcceptanceTest.tcABRealPublishAndWantedContact`，真实 Session/CSRF/HTTP |
| 首次发布匹配及两个关键词去重 | 通过 | 合成商品 79，买家 1 条通知，卖家 0 条 |
| 任意方向拉黑过滤 | 通过 | 买家拉黑卖家、卖家拉黑买家时分别发布商品，买家通知均为 0 |
| 发布回滚 | 通过 | 同一事务发布后回滚，商品和对应通知均为 0 |
| 编辑、下架后重新上架 | 通过 | 商品 79 对应通知保持 1 条 |
| 点击通知后的商品详情与会话隔离 | 通过接口层 | 商品详情 HTTP 200，通知列表包含商品引用，查看后会话总数不变 |
| 求购联系 | 通过接口层 | 求购帖 2 详情 HTTP 200，联系 HTTP 200，创建会话 32，业务键为负求购帖 ID |
| 浏览器订阅新增、查看、删除 | 通过，但分类筛选有缺陷 | 当前代码独立服务 `18086/5180`，合成账号 83 新增并显示关键词订阅，删除后回到空状态。可选分类请求失败，见下文 |
| 浏览器通知与商品跳转 | 通过 | 合成收件人 81 在系统通知页看到商品 79 的上新提醒，点击“查看商品”进入 `/items/79`，独立库复核该商品会话数仍为 0 |
| 浏览器求购联系与聊天 | 通过 | `/wanted` 展示求购帖 2 与匹配商品，点击联系进入 `/messages?conversation=33`，合成普通消息发送成功 |
| 浏览器拉黑、信誉和举报入口 | 通过 | 会话 33 展示 100 分信用等级；拉黑后历史消息保留、输入禁用，解除后输入恢复。商品 79 详情展示信誉分和举报入口 |
| 发布匹配高并发、真实外部 AI 语义 | 未验证 | 本轮专项不覆盖 |

最新 Surefire 报告时间为 2026-12-23 19:38，专项 1/1 执行、0 失败、0 错误、0 跳过。此前本地定向后端 64 项通过、1 项真实库条件跳过，前端 61/61、生产构建通过。A/E 补发夹具修正已在本地提交 `bcd3911ef5c84d0a231352a39689f67acafed479`，原真实 MySQL 专项 3/3 通过。

## 浏览器发现的问题

在 `http://127.0.0.1:5180/me/subscriptions` 登录合成账号后，商品分类下拉框无法加载，表单出现红色“服务暂时不可用，请稍后重试”。无分类的关键词订阅仍能新增、显示和删除。前端 `SubscriptionView.vue` 调用 `listCategories()`，后者请求 `/api/v1/categories`；当前后端仅找到 `/api/v1/admin/categories` 的分类管理接口。分类筛选订阅因此未通过浏览器验收。复现截图为 [订阅分类不可用](acceptance/ab/subscription-category-unavailable.png)。需 B 与 E 核对公开分类接口契约并由对应负责人修复，本轮不改他们的业务代码。

正式迁移编号及统一数据库设计仍需团队确认。更大并发范围留待后续验收。A/B 页面验收目前为部分通过，待分类接口问题解决后复验。

## 公共分类接口修复复验（2026-12-23）

在干净的 `zc` 上将 B 的 `2f803c6031f81cc1c1c3258fbee8d70272b73a27` 普通合并为 `035f6c0fb89ec54a98c1f278166d1c1ca00b54c3`。B 的这次增量只有 `CategoryPublicController` 和对应测试；新增 `GET /api/v1/categories`，复用 E 的 `CategoryService`。E 的管理接口仍位于 `GET /api/v1/admin/categories`，路径不冲突。旧版 18086/5180 服务没有停止；合并代码使用 `scripts/Start-ABCategoryAcceptance.ps1` 启动在 18088/5182，连接独立库 `campus_market_cross_test`。

| 复验项目 | 结果 | 实际证据 |
| --- | --- | --- |
| 普通用户公共分类 | 通过 | 合成账号 84 登录后，`/me/subscriptions`、`/items/publish`、`/items` 均加载 5 个现有启用分类；无先前的“服务暂时不可用”。H2 公共接口测试断言 HTTP 200 及 `OK` 响应。 |
| 停用分类及停用父级的子分类 | 通过 | 独立库临时插入 900000 停用父级、900001 启用子级、900002 启用父级、900003 停用子级；浏览器刷新后筛选框仅出现 900002。四条临时分类已删除，剩余 0 条。H2 测试还断言相同过滤规则。 |
| 分类订阅选择并保存 | 通过 | 在 `/me/subscriptions` 选择“数码”并保存合成关键词“分类修复联调”；页面显示“订阅已添加”及“分类：数码”，独立库 `keyword_subscription` 中账号 84、分类 2 的记录为 1 条。 |
| 商品发布页和首页分类 | 通过 | `/items/publish` 的“选择商品分类”及 `/items` 的“按分类筛选”均展示分类；首页真实库临时分类过滤结果如上。未实际发布商品。 |
| 管理端接口回归 | 通过 | `CategoryAdminApplicationTest` 4/4：普通用户访问管理分类 HTTP 403，分类启停及错误响应保持原契约；新增公共接口测试 2/2，合计定向回归 6/6。 |

临时分类测试前已备份独立库至忽略目录 `database/backups/campus_market_cross_test_before_category_filter_20261223_220047.sql`（116755 字节）；未操作正式库。原“分类下拉加载失败”缺陷已由 B 的修复解决，旧截图保留为历史复现证据。上述浏览器和 H2 结果不能替代完整 B/E 分类治理及正式迁移验收。
