# M08 管理端 API 契约草案

> 状态：开发草案，跨模块服务方法和请求字段需 A、B、C、D 负责人确认后定稿。

> 当前进度：工作台、商品审核、举报处置、分类、用户治理与审计均已接入真实接口，并在隔离 MySQL 和浏览器核对。封禁结果见 M08_BAN_MYSQL_INTEGRATION_RESULTS.md；全量后台结果见 M08_FULL_ADMIN_INTEGRATION_RESULTS.md。全局迁移编号仍需团队核定。

## 1. 约定

- API 前缀：`/api/v1/admin`。
- 响应统一使用 `ApiResponse`：`code`、`message`、`data`。
- 管理员身份、角色与资源权限由后端校验；不能只依赖前端隐藏按钮。
- 分页字段、排序规则、时间格式和错误码需要在首次实现前与团队统一。
- 管理端只读取必要的用户信息；不得将邮箱、学工号等个人信息暴露给普通用户。

## 2. 页面操作到 API

| 页面操作 | 草案接口 | 负责数据/协作方 |
|---|---|---|
| 首页统计 | `GET /summary` | 聚合 M02、M07、M08；统计口径需确认 |
| 商品审核列表 | `GET /items/audit` | 商品数据归 M02 |
| 通过或强制下架商品 | `POST /items/{itemId}/audit` | M08 编排，商品状态由 M02 修改；强制下架必须记录原因 |
| 举报列表 | `GET /reports` | 举报记录归 M07 |
| 处理举报 | `POST /reports/{reportId}/decision` | 举报结果由 M07 记录；商品、账号或订单操作分别调用 M02、M01、M04 |
| 分类列表 | `GET /categories` | M08 维护 |
| 新增分类 | `POST /categories` | M08 维护 |
| 修改或启停分类 | `PUT /categories/{categoryId}` | M08 维护 |
| 停用或启用分类 | `PATCH /categories/{categoryId}/status` | M08 维护；只更新状态，不物理删除 |
| 用户列表 | `GET /users` | 已接入 M01 只读账号目录；仅管理员可访问 |
| 管理员取消单笔订单 | `POST /orders/{orderId}/cancel` | 已按 C 契约接入，E 鉴权和审计，C 执行取消；详情见 M08_C_ORDER_INTEGRATION.md |
| 封禁用户 | `PUT /users/{userId}/ban` | E 编排账号、商品、订单、通知及审计；请求体 `{ "reason": "..." }` |
| 解封用户 | `PUT /users/{userId}/unban` | E 调用 M01 恢复账号并写审计；不恢复已取消订单或下架商品 |
| 审计日志列表 | `GET /audit-logs` | M08 维护，只读、追加写入 |

## 3. 请求字段草案

商品审核：

```json
{
  "decision": "approve | force_off_shelf",
  "reason": "强制下架时必填"
}
```

举报处理：

```json
{
  "decision": "uphold | reject",
  "action": "none | force_off_shelf_item | suspend_user | cancel_order",
  "reason": "处理说明"
}
```

分类新增/修改：

```json
{
  "parentId": null,
  "name": "教材与书籍",
  "sortOrder": 10,
  "enabled": true,
  "reason": "按商品与求购分类规划新增"
}
```

分类修改使用相同字段。`parentId` 为空表示一级分类，否则为二级分类；最多两级，同级名称唯一。启停请求为 `{ "enabled": false, "reason": "..." }`。不提供物理删除分类的接口。交友、约会类目由服务端拒绝。分类变更和对应 `audit_log` 必须在同一事务内完成。

用户状态：

```json
{
  "status": "active | banned",
  "reason": "处理说明"
}
```

字段名、枚举值和是否采用软删除仍需与 SRS、数据库设计及各模块负责人对齐；上面的 JSON 仅用于接口评审，不是已冻结的协议。封禁的重复操作审计及并发失败提示按 SRS V1.5 BR-P1-08-01/02 执行。

封禁请求使用 `{ "reason": "处理说明" }`。范围变化最多尝试 3 次，耗尽返回 `409 BAN_SCOPE_CONFLICT`；历史订单缺失合法会话返回 `409 CONVERSATION_REQUIRED`，不自动重试。E 的结构化审计迁移仍处于草案阶段，正式迁移编号待团队确认。

## 4. M08 服务依赖

- 管理端通过 M01 `CurrentUserService.requireAdmin()` 实时校验身份、角色与账号状态，并从返回值获取审计操作者 ID。登录及 CSRF 使用 M01 的 Session 和令牌机制，不依赖客户端提交的身份字段。

- M08 自己维护分类和审计日志，不直接写其他模块的数据表。
- 商品审核通过 M02 的应用服务执行，避免绕过商品状态机和订单约束。
- 举报记录由 M07 查询和更新；M08 负责审核判断及调用处置动作。
- 用户封禁由 E 统一编排，M01 更新账号状态并在事务提交后使现有 Session 失效；商品、订单和通知分别调用 A/B/C 的批量协作接口。
- 管理员取消订单由 M04 校验订单状态并协调 M02 更新商品状态。
- 每次处置应在 M08 记录操作者、动作、目标、理由和时间；跨模块操作失败时不能留下“已处理”的假记录。

## 5. 实现前需要定稿的项目

1. M01、M02、M04、M07 对外提供的 Java Service 接口、DTO 和异常类型。
2. 举报处置结果与目标操作的事务边界、重复提交和失败回滚规则。
3. 分类层级与禁用词规则已按 SRS 落入当前实现；M02 需确认商品与求购共享分类的查询接口及父级停用时的叶子分类过滤方式。
4. 审计日志字段、查询过滤、排序/分页和保留期限。
5. 管理员认证接入方式、角色字段和未登录/无权限响应。
6. 当前按全组规范手动执行版本化迁移脚本；后续若引入迁移工具，由团队统一评审后再调整。
