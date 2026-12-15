# M08 用户封禁阶段性联调结果

2026-12-15。初次验证以 ABC `b070bf9`、B `origin/lyj`、C 早期 `origin/ymz` 及 E 本地代码组合于 `.image-diagnosis/m08-ban-validation/source`。随后以 ABC `87193c3`、C 最终 `311deb6`、B `origin/lyj` 和 E 当前代码重新组合于 `.image-diagnosis/m08-ban-validation-latest/source` 回归；**这些目录不是已合入的正式集成分支**。

## E 接入范围

- `PUT /api/v1/admin/users/{id}/ban`：服务端管理员鉴权，禁止自封禁及锁内 `role=admin` 目标；理由 trim 后 1–200 字符。
- 每次尝试在独立 `READ_COMMITTED` 可写事务中按商品、订单、用户顺序预锁并复核。仅 `BanScopeConflictException` 触发最多 3 次重收候选；耗尽返回 `409 BAN_SCOPE_CONFLICT`。`CONVERSATION_REQUIRED` 不重试。
- 卖家商品静默下架先于 C 系统批量关单；买家待交易商品在取消后由 B 恢复策略处理；只对 C 实际取消的订单批量写双方 `ACCOUNT_BANNED_CANCELLED`。重复无变化不再写审计，首次及补充处置写结构化结果。
- 审计明细表脚本位于 `database/migrations/drafts/M08__create_audit_log_detail.sql`，正式迁移编号尚未冻结；E 的审计列表可返回 `detailJson`。应用该脚本前不能部署此版审计列表及封禁入口。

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

## 尚待验收

- C `311deb6` 已将普通订单创建的买卖双方账号行锁屏障、接单全范围预锁及其他写路径调整合入，并报告 19/19 项真实 MySQL 集成测试通过。E 与 B/C 联合并发范围变化尚未在正式合并基线复验。
- 尚未执行 E 封禁范围扩展的真实并发重试、补充处置的真实 MySQL、前端浏览器操作或正式迁移/分支合并验收。A 提到的 4 项旧 H2 夹具失败未纳入本轮 E 定向结果。
