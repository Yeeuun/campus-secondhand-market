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

这些 ID 属于本次测试进程中的内存数据库，进程结束后不可用于共享后台查队列。此次没有执行共享 MySQL HTTP 验收，不能据此宣称共享环境已有两个举报单或已计分评价。共享联调所需的评价 ID 仍需在目标环境创建或查询。

举报成立后的扣分流程待业务明确：适用裁决、被扣用户以及各裁决分值。此次不新增自动扣分规则。

详细本机测试输出在 `backend/target/m07-acceptance-run.log` 及 `backend/target/surefire-reports/`（构建产物，不提交）。
