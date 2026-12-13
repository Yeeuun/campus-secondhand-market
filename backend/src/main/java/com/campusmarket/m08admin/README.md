# M08 管理员与举报处置 模块

- 负责人：E
- 职责：分类维护、商品审核、举报处置、用户管理、订单协助处理和审计日志。
- 协作边界：调用 M07 举报服务、M02 商品审核服务、M01 账号管理服务、M04 管理员订单服务；category 与 audit_log 归 E 维护。

## 分层约定

- `controller/`：HTTP 接口适配，不承载业务规则。
- `service/`：本模块用例和对外协作接口。
- `dto/`：请求、响应及跨模块数据对象。
- `entity/`：本模块持久化实体。
- `repository/`：本模块数据访问。

## 当前实现

- 分类管理和分类审计接口：`/api/v1/admin/categories`、`/api/v1/admin/audit-logs`。
- 数据库迁移：`database/migrations/V001__create_category_and_audit_log.sql`。
- 分类最多两级，同级名称唯一；停用只更新状态，不物理删除；禁止交友、约会类目。每次新增、编辑或启停都必须填写理由，并在同一事务写入审计日志。
- 所有 `/api/v1/admin/**` 接口默认拒绝未登录和非管理员请求。M01 接入时须设置 Principal、`ADMIN` 角色，并由可信认证过滤器写入 `authenticatedUserId` 请求属性；未接通前前端继续使用 mock 模式。
- 商品、用户、订单和举报数据仍由 M02、M01、M04、M07 分别负责。新增跨模块方法、字段和状态前，由相关模块负责人先确认 `docs/INTEGRATION.md`；M08 不直接修改其他模块的数据表。
