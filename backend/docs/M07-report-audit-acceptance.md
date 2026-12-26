# M07 举报送审接入验收

- 基线：`team/codex/sprint2-governance`，`429063a59e87e55a93a1accecac897b674bb77f8`。
- 接入分支：`codex/report-audit-intake`。
- 本地执行日期：2026-12-22。
- 执行：backend 下 `mvn -Dtest=M07ReportAuditAcceptanceTest,AiAuditFlowTest,DContractTest,CreditIntegrationTest test`。
- 结果：33 tests，0 failures，0 errors，0 skipped，BUILD SUCCESS。

## 实测结果

| 场景 | 本次隔离 H2 举报 ID | 结果 |
| --- | --- | --- |
| 新举报 + success 模式 | 1 | 原事务提交前无审核记录，提交后产生一条 report 审核记录 |
| 重复提交相同举报 | 1 | duplicate=true，复用举报，不再调用送审 |
| 新举报 + timeout 模式 | 2 | 提交少于 2 秒返回，约 8 秒后 degraded / manual_review，举报保持 pending |
| 新举报回滚 | 不保留 | 举报和审核记录均未保留 |

送审上下文中的电话、邮箱、微信号和 token 被过滤，图片为空列表。sourceKey 为 `report-submit-{举报ID}`，不依赖请求时间或随机值。

以上 ID 属于最初的内存数据库验收。后续已完成下面的独立本地 MySQL HTTP 验收；MySQL 中的 ID 虽然相同，但属于另一数据库。

本节记录原 M07 送审验收，当时尚未接入举报成立扣分。后续已按 SRS V2.7 完成固定扣分、事务回滚与真实 MySQL／HTTP 验收，见 [M09 V2.7 验收记录](../../docs/M09_V27_MYSQL_ACCEPTANCE.md)。

详细本机测试输出在 `backend/target/m07-acceptance-run.log` 及 `backend/target/surefire-reports/`（构建产物，不提交）。

## 追加：本地 MySQL 真实 HTTP 验收

2026-12-22 使用 MySQL 8.0.44，地址 `127.0.0.1:33080`，独立数据库 `campus_market_m07_http`。数据已保留；不是团队远端共享库。数据库实例通过 `.tools/m07-mysql.ini` 启动，配置绑定回环地址，数据位于 `.runtime/m09-mysql`。HTTP 验收后临时 Spring Boot 服务已随测试退出，MySQL 实例继续运行。

使用实际 Spring Boot 随机端口、验证码登录、Session Cookie、CSRF、HTTP `/api/v1/reviews`、`/api/v1/reports` 和信誉查询接口。新建合成用户及已完成订单作为前置数据；评价、举报和计分流水均经业务接口生成。邮件和审核模型采用显式本地模拟，无外部模型调用。

| 模式 | 举报 ID | 审核 ID | HTTP 提交耗时 | 结果 |
| --- | --- | --- | --- | --- |
| success | 1 | 1 | 41 ms | success / review_report |
| timeout | 2 | 2 | 34 ms | 约 8 秒后 degraded / manual_review，摘要为“模型调用超时，请人工复核。” |

两次均重复提交，返回相同举报 ID、`duplicate=true`；独立 SQL 查询确认各只有一条审核记录，两个举报状态都仍是 `pending`。

可用于联合复核的已计分评价：**review ID=1**，被评价用户 **2**，好评，`credit_score_log.id=1`，`delta=+2`，`balance=102`，`is_void=0`，用户当前信誉分 **102**，评价未隐藏。额外生成评价 2，用户 4，亦已计分。此次未执行隐藏评价，保留待复核状态。

success、timeout 两个独立应用进程各运行 `ADMySqlHttpAcceptanceTest#reportAuditAndScoredReview` 一次，均为 1 test / 0 failures / 0 errors / 0 skipped / BUILD SUCCESS。详细日志为 `backend/target/m07-mysql-success.log`、`backend/target/m07-mysql-timeout.log`；可提交的结构化证据见同目录 `M07-mysql-success-result.json` 和 `M07-mysql-timeout-result.json`。

复现需在 backend 设置 `AD_MYSQL_ACCEPTANCE=true`、`AD_MYSQL_USERNAME`、`AD_MYSQL_PASSWORD`，`M07_MYSQL_URL=jdbc:mysql://127.0.0.1:33080/campus_market_m07_http?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai`，分别以 `M07_MODEL_MODE=success`、`timeout` 执行 `mvn -Dtest=ADMySqlHttpAcceptanceTest#reportAuditAndScoredReview test`。仅允许该专用本地 URL；每次追加合成记录，生成的 ID 会变化。
