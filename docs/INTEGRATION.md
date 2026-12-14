# 项目接口与联调约定（初稿）

当前 ABCD 实现与验证以 [ABCD 整合说明](INTEGRATION_ABCD.md) 为准；下文保留原始协作约定。

本文用于项目骨架阶段的前后端对接。已由 Sprint 1 基线和两份一期设计说明书确定的规则标为“基线”；接口字段和状态细节未定的内容标为“待模块负责人确认”。不要将示例字段直接视为已冻结的最终契约。

## 1. 本地地址

| 服务 | 默认地址 | 备注 |
|---|---|---|
| Vue/Vite | `http://localhost:5173` | `/api` 与 `/uploads` 代理到后端 |
| Spring Boot | `http://localhost:8080` | API 前缀 `/api/v1` |
| 健康检查 | `GET /api/v1/health` | 验证后端进程可用，不代表数据库已连接 |
| 图片 | `/uploads/{relative-path}` | 数据库保存相对 URL；上传实现待模块联调 |

## 2. 通用响应

成功示例：

```json
{
  "code": "OK",
  "message": "操作成功",
  "data": {}
}
```

失败示例：

```json
{
  "code": "INVALID_INPUT",
  "message": "请求参数不合法",
  "data": null
}
```

状态码基线：`400` 参数错误，`401` 未登录或会话过期，`403` 越权，`409` 商品或订单状态冲突，`503` 外部依赖不可用。各业务模块需补充本模块的错误码、字段错误定位格式和冲突刷新策略。

## 3. 登录态与权限

- 用户身份由后端 Session 确认，不接收前端提交的 `userId` 作为可信操作者身份。
- 浏览器使用 Cookie 保存会话；前端跨请求需按最终部署域名配置凭证策略。
- 管理接口必须在服务端检查管理员角色；普通用户请求返回 `403`。
- 每个资源写操作还需校验归属权、当前状态和账号状态。
- 前端 UI 控制只用于交互，不替代后端鉴权。

## 4. 模块接口与协作边界

以下路由来自软件设计说明书，是首轮联调草案。Controller 负责 HTTP 入参与响应；模块间优先调用 Service，不通过 HTTP 自调。

| 模块 | 已知路由/能力 | 提供方需要确认 |
|---|---|---|
| M01 A | `/auth/code`、`/auth/login`、`/auth/logout`；账号封禁后会话失效 | Session Cookie 名、CSRF 方案、管理员身份字段、账号状态更新方法 |
| M02/M03 B | `/items`、`/items/{id}`、`/favorites`；管理审核与强制下架 | 商品审核和状态的 DTO、强制下架 Service 方法、事务边界 |
| M04 C | `/orders`、接单/拒绝/取消/完成；管理员介入取消 | 管理员取消入口/Service 方法、订单状态和商品恢复规则 |
| M05 A | `/conversations`、`/messages`；下架或封禁后会话只读 | 校验账号与商品状态的方法、现有会话只读处理方式 |
| M06/M07 D | `/reviews`、`/reports`；维护举报记录和重复举报合并 | 举报队列查询字段、处理结果写回方法、终态枚举 |
| M08 E | `/admin/items/audit`、`/admin/reports`、`/admin/categories`、`/admin/users/{id}/ban`、`/admin/audit-logs` | 分页/筛选参数、请求体、动作枚举、各错误码和权限策略 |

**E 的数据所有权：**维护 `category` 和 `audit_log`；举报记录由 D 维护，E 读取队列并在 D 约定的业务方法中回写处置结果。E 负责协调调用 B 下架商品、A 封禁用户、C 取消订单；不要在 E 模块直接绕过这些模块修改其所有者数据。

## 5. E 模块联调契约清单

开始跨模块联调前，在这里补齐并经双方确认：

| 项目 | 需要冻结的内容 |
|---|---|
| 举报队列 | 状态筛选值、对象类型、分页参数、关联对象详情结构、举报处理 Service 方法 |
| 举报处置 | 驳回/成立等状态变化；成立时可调用的处置动作及其目标对象校验；处置理由约束 |
| 商品审核 | 通过只改审核状态；强制下架需执行 B 的商品状态逻辑并写审计记录 |
| 用户封禁 | A 更新账号并失效 Session；B 下架在售商品；并发请求在各写入口复查账号状态 |
| 订单介入 | 管理员取消的 C 侧方法、原因字段、取消后商品状态规则 |
| 分类 | 名称唯一范围、排序和启用字段、已引用分类不可删除的错误响应 |
| 审计日志 | 动作类型、对象类型、理由字段、查询筛选与留存策略；日志 API 只读 |

当前前端 mock 所用值仅为页面演示数据。后端枚举冻结后，应在 `frontend/src` 的 API 类型/映射层统一替换，禁止在各页面分别硬编码一套状态值。

## 6. 关键状态约定

- 商品状态：`on_sale`、`sold`、`off_shelf`。
- 商品审核状态：`pending`、`approved`、`rejected`。
- 订单状态（逻辑名）：`pending_confirm`、`pending_trade`、`completed`、`rejected`、`cancelled`。
- 分类被商品引用时不可物理删除；具体是否提供停用，须按 Sprint 1 基线和团队最终数据模型确认。
- 审计记录追加写入，只提供查询，不提供更新或删除接口；设计要求保留不少于 180 天。

## 7. 联调顺序建议

1. 后端健康检查和统一响应格式。
2. 登录态、管理员权限和 Cookie 行为。
3. 分类读写、商品审核队列、审计日志持久化。
4. 举报队列与 D 的处理结果回写。
5. 强制下架、账号封禁、订单介入取消的跨模块调用。
6. 两个独立浏览器会话验证封禁、会话失效、越权拒绝和数据状态一致性。

## 8. 持久层统一约定

全组统一采用 Spring JDBC（JdbcTemplate）访问 MySQL。每个模块只通过自己的 Repository 读写所属表；跨模块业务通过模块 Service 契约调用。迁移脚本按版本追加，已共享的历史脚本不回写。各成员使用本机数据库，环境变量和建库步骤见 DATABASE_ACCESS.md。

## 9. M01 MVP 补充（2026-12-12，待联调冻结）

M01 已实现后端登录与资料；其他模块状态不变。详见 [API 契约](m01/M01-API契约.md) 和 [Java 协作签名](m01/M01-模块协作说明.md)。

- 新增 GET /api/v1/auth/csrf，写请求均携带 X-CSRF-TOKEN；登录轮换 Session ID 并使旧 CSRF 失效，前端重新领取。Cookie 暂定 JSESSIONID、HttpOnly、SameSite=Lax、空闲 30 分钟；HTTPS 设置 SESSION_COOKIE_SECURE=true。
- /api/** 和 /uploads/** 统一保护：健康检查、CSRF、发码、登录允许匿名，其余须登录。角色与资源归属仍由各模块 Service 检查。
- CurrentUserService.requireCurrentUserId() 提供可信身份；requireCurrentUser() 返回内部账号，不直接序列化公开。AccountStatusService.setBanned(long, boolean) 检查当前管理员，在外层事务提交后失效目标全部已有 Session。
- GET/PATCH /users/me、GET /users/{id}/profile 已实现；B/D 数据暂返回 NOT_INTEGRATED，等待 ProfileQueries 适配。
- A 暂维护 POST /uploads，仅 avatar，JPEG/PNG、2 MiB 暂定；B/D 扩展 usage 前先协调，不创建竞争路由。
- 冷却暂定 HTTP 429 CODE_COOLDOWN，邮件失败 503 MAIL_UNAVAILABLE；SQL 位于 migrations/drafts，编号待协调，不自动执行。
- Mock 仅显式 dev/test 本机文件收件，生产不降级；真实 MySQL／SMTP 状态以 M01 测试记录为准。

M01 前端已按原始 HTML 原型实现登录与个人资料，启动见 frontend/README.md。本轮联调统一使用 `http://127.0.0.1:5173` 与 `http://127.0.0.1:8080`，避免混用主机名；Vite 代理 /api 和 /uploads。请求层统一携带 Cookie 与写请求 CSRF，登录后刷新令牌，401 返回登录。上方本地地址表保留初始骨架示例，M01 实际联调以本段为准。H2 浏览器验收结果见 m01/M01-测试记录.md，不代表 MySQL 验收。

### A/B 第一阶段集成分支

`integration/ab` 已将 B 商品／收藏页面与 A 登录、资料、消息页面放入同一前端；B 身份助手调用 A `CurrentUserService`，商品和用户数据通过 Java Service 边界协作。默认的 `POST /api/v1/uploads` 由 A Controller 提供：`avatar` 由 A 校验归属，`item`／`review` 使用公共 `UploadStorage` 委托 B。详细适配及待验收项见 [A/B 集成记录](INTEGRATION_AB.md)。该分支未运行数据库迁移；B V001 与 A V001 草案编号待统一协调。

2026-12-13 补充：M01 已单独通过本机 MySQL 8.0.39 的 17 项自动化验收及浏览器／重启持久化验证，和 25 项 H2／配置回归明确分开记录。两表草案只在确认空的本机 campus_market 执行，V001 尚未团队冻结；其他模块未接入。启动与本机 DPAPI 配置见 M01 README 和数据库设计，真实 SMTP 仍未验收。

## 10. M05 独立实现补充（待跨模块联调冻结）

M05 已实现 /conversations、/{id}/messages 读写，以及补充 POST /conversations/{id}/read；复用 M01 Session/CSRF。详见 docs/m05 的API、数据库和模块协作文档。M01真实SMTP收件与登录已由用户确认，以上“未验收”为早期历史状态；本轮M05仅用Mock，不主动发邮件。

B需实现 ItemMessagingQuery.find/lock，提供可信卖家、商品标题、on_sale/sold/off_shelf，并让状态写入配合同一商品行锁。缺少B明确不可用；本机合成适配器不代表真实跨模块验收。sold既有会话仍可写，下架或封禁只读并保留历史。首次已售建会话暂拒绝，待确认。E仍调用M01的AccountStatusService；本轮不写商品／订单／审计表。

迁移 database/migrations/drafts/V002__m05_messages.sql 仅本机草案，编号尚未分配，不修改已共享迁移历史。前端消息入口 /messages；B商品详情可跳 /messages?itemId=id 或调用创建后跳 /messages?conversation=id。B/C/E真实联调与云部署尚未完成。
