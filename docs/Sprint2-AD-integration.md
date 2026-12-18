# Sprint 2 A/D 联调记录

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
| 真实 MySQL | 迁移和约束检查通过。JDBC 需要测试库密码，当前只有原生 login-path，应用层 HTTP、历史回填与并发未验证。 |

截图为 H2 合成数据，临时预览服务已退出。

![聊天信用与内容风险提示](screenshots/AD-chat-h2.jpg)

![公开主页](screenshots/AD-profile-h2.jpg)

![个人信誉](screenshots/AD-credit-h2.jpg)

## 待协调

- D 提供可在独立测试库调用的回填入口，安排应用层 MySQL 评价、重复计分及并发锁序验证。仅允许连接 `campus_market_cross_test`，不得运行会创建或删除其他数据库的 `CreditMySqlTest`。
- E 实现 `CreditGovernancePort` 的审计及权威处罚裁决后，验证隐藏评价和处罚重算。当前默认治理适配返回 503，相关事务回滚。
- 团队统一 M09、M13、M05 迁移编号及发布顺序。暂未 Push。
