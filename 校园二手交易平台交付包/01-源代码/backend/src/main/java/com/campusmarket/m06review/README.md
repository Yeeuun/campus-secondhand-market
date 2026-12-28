# M06 评价模块

- 负责人：D
- 职责：完成交易后的双向评价及信誉展示数据。
- 协作边界：依赖 M04 已完成订单状态；评价记录由 D 维护。

## 分层约定

- `controller/`：HTTP 接口适配，不承载业务规则。
- `service/`：本模块用例和对外协作接口。
- `dto/`：请求、响应及跨模块数据对象。
- `entity/`：本模块持久化实体。
- `repository/`：本模块数据访问。

已实现 `ReviewController`、`ReviewService`、`JdbcReviewRepository`、`ReviewScheduler`，覆盖资格检查、双向评价、列表及到期补评。DTO 与实体分别在 dto/entity；跨模块订单与上传通过 service 下的 `OrderPort`、`ImagePort` 接入。

正式环境不得直接查询其他模块的所属表；演示/测试适配仅用于夹具。生产定时任务默认关闭；须先由 C 提供 CompletedOrderQueryPort，再显式设置 d.scheduler.enabled=true。当前接入范围、迁移和验证结果见 [D 整合说明](../integration/abcd/README.md)。
