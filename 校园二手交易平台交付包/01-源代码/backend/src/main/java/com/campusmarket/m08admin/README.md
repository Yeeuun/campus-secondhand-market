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
- 单笔管理员取消入口：`POST /api/v1/admin/orders/{id}/cancel`，请求体 `{ "reason": "..." }`。E 校验身份并在显式 `READ_COMMITTED` 事务内调用 C 的 `cancelByAdmin`、追加 `ORDER_CANCELLED` 审计。依赖 C 的正式订单模块，验证范围见 `docs/M08_C_ORDER_INTEGRATION.md`。
- 用户治理入口：`GET /api/v1/admin/users`、`PUT /api/v1/admin/users/{id}/ban` 与 `PUT /api/v1/admin/users/{id}/unban`。封禁/解封请求体均为 `{ "reason": "..." }`。E 按 A/B/C 的批量接口预锁、复核、处置与通知，在独立 `READ_COMMITTED` 事务中最多尝试 3 次；仅范围冲突重试。首封及补充处置写结构化审计，重复无变化不新增审计；解封仅恢复账号状态并写审计，不自动恢复已取消订单或已下架商品。审计明细表见 `database/migrations/V010__m08_audit_log_detail.sql`。
- 数据库迁移：`database/migrations/V001__create_category_and_audit_log.sql`。
- 分类最多两级，同级名称唯一；停用只更新状态，不物理删除；禁止交友、约会类目。每次新增、编辑或启停都必须填写理由，并在同一事务写入审计日志。
- 所有 `/api/v1/admin/**` 接口由 E 拦截器调用 M01 `CurrentUserService.requireAdmin()` 实时校验登录状态、管理员角色和账号状态。写操作的审计操作者 ID 从该服务返回的当前身份中获取，不接受客户端传入的身份字段。前端 `/api/v1/users/me` 的 role/status 仅用于展示入口，不能替代后端鉴权。写请求通过 `GET /api/v1/auth/csrf` 获取令牌，并在 `X-CSRF-TOKEN` 请求头中发送。
- 商品、用户、订单和举报数据仍由 M02、M01、M04、M07 分别负责。新增跨模块方法、字段和状态前，由相关模块负责人先确认 `docs/INTEGRATION.md`；M08 不直接修改其他模块的数据表。
