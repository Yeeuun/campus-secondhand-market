# M08 用户治理联合联调结果

2026-12-15。初次验证以 ABC `b070bf9`、B `origin/lyj`、C 早期 `origin/ymz` 及 E 本地代码组合于 `.image-diagnosis/m08-ban-validation/source`。随后以 ABC `87193c3`、C 最终 `311deb6`、B `origin/lyj` 和 E 当前代码重新组合于 `.image-diagnosis/m08-ban-validation-latest/source` 回归；**这些目录不是已合入的正式集成分支**。

## E 接入范围

- `PUT /api/v1/admin/users/{id}/ban`：服务端管理员鉴权，禁止自封禁及锁内 `role=admin` 目标；理由 trim 后 1–200 字符。
- 每次尝试在独立 `READ_COMMITTED` 可写事务中按商品、订单、用户顺序预锁并复核。仅 `BanScopeConflictException` 触发最多 3 次重收候选；耗尽返回 `409 BAN_SCOPE_CONFLICT`。`CONVERSATION_REQUIRED` 不重试。
- 卖家商品静默下架先于 C 系统批量关单；买家待交易商品在取消后由 B 恢复策略处理；只对 C 实际取消的订单批量写双方 `ACCOUNT_BANNED_CANCELLED`。重复无变化不再写审计，首次及补充处置写结构化结果。
- 审计明细表脚本位于 `database/migrations/V010__m08_audit_log_detail.sql`；E 的审计列表可返回 `detailJson`。应用该脚本前不能部署此版审计列表及封禁入口。

## 自动化与真实 MySQL

- 组合源码以 Java 17 编译 229 个源文件成功。`UserBanServiceTest` 8 项和原 `OrderAdminIntegrationTest` 16 项共 24 项通过、0 失败。封禁测试使用 H2、真实 E 事务与审计仓储，A/B/C/M05 为测试替身；不等同于四方数据库验收。
- 真实后端启动于临时 `127.0.0.1:8082`，连接已有隔离 MySQL 8.0 测试库 `campus_market_ce_1214`，运行正式 A/B/C/M05/E 适配器及模拟邮件。原 `campus_market` 和 8080/8081 服务未修改。
- 缺失合法会话：卖家/买家封禁均返回 `409 CONVERSATION_REQUIRED`，目标账号、活动订单、待交易商品、通知和审计状态保持原样；没有自动重试。
- 补齐合成订单的合法会话后，卖家封禁成功：2 笔 `pending_trade` 订单变为 `cancelled`、`cancel_by=system`，2 件对应商品保持 `audit_status=approved` 并转 `off_shelf`，双方共写 4 条封禁通知，新增 1 条 `USER_BANNED` 审计及结构化明细。
- 同样流程下买家封禁成功：2 笔订单系统取消，2 件待交易商品恢复 `on_sale`，双方共写 4 条通知，新增 1 条审计及明细。
- 隔离库已有审计失败触发器在理由 `ce-audit-failure` 时拒绝审计插入。验证返回失败后，账号、商品、订单、通知和审计均回滚。
- 测试前先备份隔离库合成数据；每轮结束后恢复并核对为 4 个用户、10 笔订单、5 个会话、5 条原审计，封禁明细 0 条。仅保留新建的 `audit_log_detail` 表结构。8082 临时服务已停止。
- 最终 C `311deb6` 组合源码重新编译并重跑 E 24 项定向测试，全部通过；真实 MySQL 卖家封禁及缺失会话回滚再次通过。测试后数据恢复到上述计数，临时 8082 服务停止。
- C 最终版要求涉及已售商品恢复的单笔管理员取消使用显式 `READ_COMMITTED` 外层事务；E 已将 `OrderAdminService.cancel` 设为该隔离级别，并通过最新 C 组合源码的原 16 项单笔取消回归。

## 正式合并基线复验

2026-12-15，E 分支已依次合入 ABC `87193c3`、B `0a63272`、C `311deb6`。ABC 的用户端保留在 `frontend/`，E 的管理员端移至 `admin-frontend/`，两套前端构建通过。后端完整 Maven 回归 237 项中 165 项执行通过、72 项按环境条件跳过、0 失败；MySQL 专项测试不计入这 165 项。

在 `campus_market_ce_1214` 隔离库、正式合并源码和临时 8082 服务上重新验证：

- 卖家和买家封禁、缺失会话时 `409 CONVERSATION_REQUIRED` 整笔回滚；审计触发器拒绝插入时账号、商品、订单和通知整笔回滚。
- 卖家封禁成功取消 2 笔活动订单、下架 2 件待交易商品，写入双方共 4 条通知及结构化审计；买家封禁成功取消 2 笔订单、2 件待交易商品恢复在售，写入双方共 4 条通知。
- `GET /api/v1/admin/users` 返回真实账号；未登录访问返回 401。重复封禁无新处置时不重复写通知或审计；人为补入一笔遗漏活动订单后，补充封禁仅取消该单，新增 2 条通知和 `USER_BAN_SUPPLEMENTED` 审计。
- `PUT /api/v1/admin/users/{id}/unban` 恢复账号状态并写一条 `USER_UNBANNED` 审计；重复解封不重复写审计。
- 并发范围扩展：预先锁住卖家一件商品，在封禁等待商品锁期间插入一件新在售商品。封禁第一次尝试发现范围变化并回滚，第二次收集候选后将新商品一并下架。测试夹具插入使用独立 `VALUES`，避免 `INSERT … SELECT` 读取被锁商品导致无效交错。
- 浏览器中用 A 用户端登录合成管理员后，自动跳转 E 管理员端；真实用户列表、解封、封禁和审计刷新均已观察到。其他管理页面仍为 mock 数据。

每轮后恢复隔离库，最终核对为 4 个用户、10 件商品、10 笔订单、5 个会话、5 条原审计、0 条封禁明细，测试卖家状态为 `active`。临时 8082、5173、5174 服务均已停止，原 `campus_market` 未修改。

## 仍需团队确认

`V010__m08_audit_log_detail.sql` 已作为 E 分支的编号迁移，依赖已存在的 M08 `V001` 基础审计表。其他模块的 `drafts/V001`～`V009` 仍未冻结为共享迁移序列；正式合入团队主线前需要数据库负责人核对最终全局编号及部署顺序。
