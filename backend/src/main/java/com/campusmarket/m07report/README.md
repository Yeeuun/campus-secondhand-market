# M07 举报提交与记录模块

- 负责人：D
- 职责：举报提交、记录维护、重复举报合并和举报查询。
- 协作边界：向 M08 提供举报查询与处理结果写入服务；被举报对象由对应业务模块维护。

## 分层约定

- `controller/`：HTTP 接口适配，不承载业务规则。
- `service/`：本模块用例和对外协作接口。
- `dto/`：请求、响应及跨模块数据对象。
- `entity/`：本模块持久化实体。
- `repository/`：本模块数据访问。

已实现 `ReportController`、`ReportService`、`JdbcReportRepository`，负责举报提交、24 小时重复复用、队列及处理结果持久化。事务与业务规则位于 Service，SQL 位于 Repository。

新增举报保存取得 ID 后，在原事务内调用 `AiAuditIntake.submit(Target.report, id, "report-submit-" + id, 脱敏上下文, List.of())`。复用旧举报时提前返回，不再次送审。上下文只含对象类型、原因与描述，过滤联系方式、邮箱、链接和凭证；不发送用户 ID、目标 ID 或订单 ID。

M10 在事务提交后异步送审，回滚不送审。`m10.local-model.mode=timeout` 下举报正常返回，审核约 8 秒后进入 `degraded` / `manual_review`（待人工复核），举报仍为 `pending`。需先部署 V011、V013 迁移。

本地链路验收：在 backend 执行 `mvn -Dtest=M07ReportAuditAcceptanceTest,AiAuditFlowTest,DContractTest,CreditIntegrationTest test`。M07 用真实 JDBC 仓储、隔离 H2 和真实异步送审，验证重复举报、脱敏、超时及事务回滚；控制台输出本次生成的两个举报 ID。测试 ID 仅属于该次隔离数据库，不能用作共享联调队列 ID。

举报成立后扣分的裁决范围、扣分对象和分值待业务确认，本次仅接入送审。已补充本地 MySQL 真实 HTTP 验收，两个举报及已计分评价均已保留，环境、ID 与结果见 [验收记录](../../../../../../docs/M07-report-audit-acceptance.md)。

`TargetPort` 通过 A/B/C 的 Service 校验目标和订单关联；E 在管理员鉴权及审计事务内调用 `ReportQueue`。不提供用户绕过 E 直接处置举报的 HTTP 入口。当前接入范围、迁移和验证结果见 [D 整合说明](../integration/abcd/README.md)。
