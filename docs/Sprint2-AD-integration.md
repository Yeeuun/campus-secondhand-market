# Sprint 2 A/D 联调记录

当前需求基线为 SRS V2.5。PO 已确认 M09、M10、M13 无实质性需求变化，沿用下述验收证据。V2.4 记录保留其原始版本。

## 集成与范围

- 基于 zc `18ac102`，普通合并 `upstream/lzy` 的 `78b3546`。`upstream/integration/abc`（`87193c3`）已是 zc 祖先，尚未包含 D。
- 三处冲突在 `ProfileSidebar.vue`、`MessagesView.vue`、`PublicProfileView.vue` 逐项合并。保留 A 的屏蔽、只读、历史消息、系统通知和内容风险提示，接入 D 的信用组件与路由。
- A 补充 `frontend/src/utils/publicProfile.js`、`frontend/src/components/AppIcon.vue`、`frontend/tests/public-profile.test.js`、`frontend/tests/ad-credit-components.test.js`；共享集成测试补充 `ABCDIntegrationTest.java` 和其 `fixtures/abcd-schema.sql`。其余 D 文件随合并引入。完整文件清单可用 `git diff --name-status 18ac102 HEAD` 查看。
- M01 的 `CreditAccountService` 使用同一数据源事务锁定用户行。评价先锁订单，随后信用服务锁用户并写流水，沿用商品→订单→用户→会话→消息的全局顺序。自动默认评价涉及两个用户的并发锁序仍需 D 在真实 MySQL 并发场景核查。
- M10 后端及 V011 与 E 的 `1ed255d` 对应文件内容一致。该提交不是 zc 或 lzy 的祖先。公共集成时先纳入 E 来源历史，再合并 zc，逐项核对同内容文件，避免重复交付；不要把 M10 算作 A 新开发。

## 数据库

仅连接 `campus_market_cross_test`。执行前已通过 `mysqldump --single-transaction` 备份到忽略的 `backend/target`，未操作 `campus_market`。在该测试库执行 D 的 `drafts/V010__m09_credit.sql` 一次。核对 `user.id` 为 bigint，`credit_score` 为 int，评价新增隐藏及更新时间，流水表存在 `(source_type,ref_id)` 唯一索引。

迁移后已有评价 1 条、信用流水 0 条。历史回填尚未执行，不能将该状态视作回填完成。应在暂停评价及处罚写入后使用 D 的 `CreditBackfillService.page(afterId)` 按游标回填，核对余额及流水，再恢复写入。测试库中使用合成事务验证唯一键重复插入影响 0 行、事务内流水 1 条、回滚后用户和流水均为 0 条。该检查验证数据库约束，尚未验证 MySQL 应用层计分或并发。

正式迁移编号待协调。D 草案 V010 与已存在的 M08 V010 冲突，V011 已用于 M10。保持草案原样，不在正式库运行。

## 验收结果

| 范围 | 结果 |
| --- | --- |
| 后端 H2 定向 | 121/121 通过，包含 ABCD、M09、D 契约、M01、M05、M13 与风险测试。随后新增边界测试后的 ABCD 10/10 通过。 |
| A/D 接口 | H2 验证登录访问、匿名拒绝、个人流水隔离、评价计分及重复评价、59/60 阈值、拉黑后公开资料及只读、解除后的下架只读、公开评价返图与邮箱过滤。 |
| 前端 | `npm test` 37/37，生产构建通过。`test:m09` 因本机缺少 vitest、jsdom、测试工具而未运行；未安装软件。新增基于现有 Vue 运行时的信用组件 59/60 测试。 |
| 浏览器 | 独立 H2、合成账号、真实 HTTP Session 登录。检查公开主页、个人信用页、聊天头部及内容风险提示同时显示。公开主页拉黑和举报按钮实测均为 76×34px、13px、400。 |
| 真实 MySQL | 迁移、约束及 A 侧 HTTP 1/1 通过。D 负责的计分并发与历史回填仍待验收，见下文。 |

截图为 H2 合成数据，临时预览服务已退出。

![聊天信用与内容风险提示](screenshots/AD-chat-h2.jpg)

![公开主页](screenshots/AD-profile-h2.jpg)

![个人信誉](screenshots/AD-credit-h2.jpg)

## 待协调

- D 提供可在独立测试库调用的回填入口，安排应用层 MySQL 评价、重复计分及并发锁序验证。仅允许连接 `campus_market_cross_test`，不得运行会创建或删除其他数据库的 `CreditMySqlTest`。
- E 实现 `CreditGovernancePort` 的审计及权威处罚裁决后，验证隐藏评价和处罚重算。当前默认治理适配返回 503，相关事务回滚。
- 团队统一 M09、M13、M05 迁移编号及发布顺序。

## A 侧收尾核对

- `git fetch upstream` 首次 TLS 握手失败，重试成功。远端 `lzy` 仍为 `78b3546`，`zc` 为 `1ca9e17`，`integration/abc` 为 `87193c3`，E 为 `1ed255d`。D 最新提交无新增变化。
- 当前本地合并提交为 `0a3f38a`。D 的提交已是该合并提交祖先。工作区新增本轮测试入口及记录，尚未提交和 Push。
- 保留上述 H2 121/121、ABCD 10/10、前端 37/37 和构建结果。此次没有重跑全套。
- 真实 MySQL 应用层已通过。用户在本机执行 `scripts/Test-ADMySqlHttp.ps1`，Surefire `ADMySqlHttpAcceptanceTest#isolatedCreditProfileChatAndBlock` 为 1/1，失败、错误、跳过均为 0。测试固定连接 `campus_market_cross_test`，启动时断言 `SELECT DATABASE()`，使用真实 HTTP、Session、CSRF 和本地模拟模型。
- 独立库只读复核得到本次合成用户 2 个、卖家 59 分、信用流水 1 条、带图评价 1 条、举报 1 条、拉黑 1 条、普通消息 3 条、风险提示 2 条、成功高风险审核 1 条。59/60 分及双向发送 409 由 HTTP 断言验证。两类提示的页面同时展示证据来自 H2 浏览器，MySQL 只验证服务端数据与接口。
- 等价的临时 H2 HTTP 烟测也为 1/1，不能替代上述 MySQL 结果。
- 烟测发现生成主键在 H2 下返回多列，已限定只读取 `id`。测试启用订单适配并禁用定时任务，避免扫描或修改其他人的测试记录。
- 如需复验，在仓库根目录运行 `./scripts/Test-ADMySqlHttp.ps1`，按提示在本机输入独立库账号和密码。脚本先核对库名和必要表，随后启动随机端口测试，启用本地模拟模型。测试固定连接 `127.0.0.1:3306/campus_market_cross_test`，追加唯一合成账号、商品、订单、评价、举报、消息及拉黑记录，保留数据供核查；上传与 Mock 邮件位于忽略的 `backend/target`。脚本不会迁移或清空数据库。
- 本次已启动仅监听回环地址的 H2 预览，HTTP 和登录后信用、聊天历史接口已验证。公开主页 [陈同学](http://127.0.0.1:15173/profiles/2)、[个人信誉](http://127.0.0.1:15173/me/credit)、[聊天](http://127.0.0.1:15173/messages?conversation=20)。先用合成账号 `adpreview1@mail.szpu.edu.cn` 登录；本地验证码在 `backend/target/ad-preview-mailbox` 的 Mock 收件文件中。聊天中可输入“站外联系”查看内容提示，页面同时显示 59 分信用警告。此预览使用 H2，不连接 MySQL。
- D 负责 M09 计分并发及历史回填验收，E 负责治理审计及处罚适配。尚未完成的项目维持待验收状态。

### 安全交付

个人分支采用普通合并，保留 D 的来源历史。E 的 M10 后端、测试、V011 和接入说明由 `853e455` 引入，来源为 `1ed255d`，文件内容已核对。E 提交不在 zc 祖先链，公共集成时先纳入 E 来源历史，再合并 zc 并核对相同文件。A 的个人分支推送不替代公共分支集成。推送前 Fetch 并核对 `upstream/zc` 为本地祖先，采用普通 `git push upstream zc:zc`。Fetch 或祖先检查失败时停止，不强推。
