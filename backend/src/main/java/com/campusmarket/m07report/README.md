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

`TargetPort` 通过 A/B/C 的 Service 校验目标和订单关联；E 在管理员鉴权及审计事务内调用 `ReportQueue`。不提供用户绕过 E 直接处置举报的 HTTP 入口。当前接入范围、迁移和验证结果见 [D 整合说明](../integration/abcd/README.md)。
