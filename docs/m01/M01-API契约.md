# M01 API 契约

状态：M01 MVP 已实现；新增响应细节和 CSRF 路由是本次暂定契约，等待团队联调冻结。需求来源：Sprint 1 SRS 4.1、一期软件设计说明书的个人资料／上传补充；公共规范来源：docs/INTEGRATION.md。

## 会话与请求顺序

所有路径使用 `/api/v1`；响应复用 `ApiResponse`。先 `GET /auth/csrf`，保留 Cookie，将 `data.token` 放在 `data.headerName`（`X-CSRF-TOKEN`）指定的头中。包括发码、登录在内的全部写请求都校验 CSRF。登录轮换 Session ID 并清除旧 CSRF，登录成功后重新 GET CSRF 再提交写请求。登出后也需重新领取。默认同源部署或 Vite `/api`、`/uploads` 代理；跨域凭证与 CORS 需随最终部署确认，目前不开放跨域。

Cookie：`JSESSIONID`，HttpOnly，SameSite=Lax，30 分钟无操作超时。HTTPS 必须设置 `SESSION_COOKIE_SECURE=true`。Session 仅保存当前实例中的认证上下文，应用重启后需重登。

## 路由

| 方法及路径 | 请求 | 成功 data |
|---|---|---|
| GET /auth/csrf | 无需登录 | `{ "headerName":"X-CSRF-TOKEN", "token":"动态令牌" }` |
| POST /auth/code | `{ "email":"学号@mail.szpu.edu.cn" }` | `{ "expiresIn":600, "retryAfter":60 }` |
| POST /auth/login | `{ "email":"学号@mail.szpu.edu.cn", "code":"收到的六位数字" }` | 本人资料，另设置 Session Cookie |
| POST /auth/logout | 已登录、CSRF；无业务请求体 | null |
| GET /users/me | 已登录 | 本人资料 |
| PATCH /users/me | 已登录、CSRF；nickname、avatarUrl 至少一项 | 更新后的本人资料 |
| GET /users/{id}/profile | 已登录；查看任意用户公开资料 | 下述公开主页结构 |
| POST /uploads | 已登录、CSRF；multipart `file`、`usage=avatar` | HTTP 201，`{ "url":"/uploads/avatars/用户ID/随机名.png" }` |

除上传成功为 201 外，成功均为 200。HTTP 响应、通用日志均不返回验证码。Mock 收件方法见模块 README。

本人资料示例（登录／GET me／PATCH me）：

```json
{"code":"OK","message":"操作成功","data":{"userId":1,"nickname":"校园同学","avatarUrl":null,"registeredAt":"2026-12-12T12:00:00Z","role":"user","status":"active"}}
```

本人资料新增 role（user/admin）和 status（active/banned），登录、GET me、PATCH me 返回相同本人 DTO；本人邮箱不返回。封禁账户被拒绝访问，因此正常成功响应的 status 为 active。公开资料不返回邮箱、role、status。前端角色只用于展示，管理员权限必须由服务端逐次读取数据库校验。

PATCH 示例：`{"nickname":"新昵称","avatarUrl":"/uploads/avatars/1/服务端生成的文件名.png"}`。nickname 去除两端空白后 1–64 个 Unicode 字符，禁止控制字符。avatarUrl 只能引用本人已上传文件；null 清除头像。拒绝 email、role、status、userId 以及其他未知字段；不允许将任意外链设为头像。

公开主页 data：

```json
{
  "user":{"userId":1,"nickname":"校园同学","avatarUrl":null,"registeredAt":"2026-12-12T12:00:00Z"},
  "onSale":{"status":"NOT_INTEGRATED","items":[]},
  "sold":{"status":"NOT_INTEGRATED","items":[]},
  "reviews":{"status":"NOT_INTEGRATED","items":[]}
}
```

`NOT_INTEGRATED` 表示 B/D 依赖未接入，不表示用户没有商品／评价。接入后由对应 Service 返回 `AVAILABLE` 与公开 DTO 集合。当前无虚构商品或评价。

V1.1 前端公开主页地址 `/profiles/{userId}`，B 商品详情传真实用户ID；聊天返回链接可使用 `?fromConversation={conversationId}`。个人中心 `/me` 为本人资料；订单、发布、收藏入口和公开主页举报入口依赖其他模块，当前只提示待接入，不返回或模拟业务数据。

## 错误

结构：`{"code":"CODE_INVALID","message":"验证码错误","data":null}`。

| HTTP | code | 条件 |
|---|---|---|
| 400 | INVALID_INPUT | 字段、类型、六位码格式、文件大小不合法；PATCH 包含非许可字段 |
| 400 | EMAIL_NOT_ALLOWED | 邮箱结构或完整域名不在白名单 |
| 400 | CODE_INVALID | 错码、未发码、已消费 |
| 400 | CODE_EXPIRED | 当前时间达到或超过发码后 600 秒 |
| 400 | CODE_ATTEMPTS_EXCEEDED | 第五次错误及其后的验证 |
| 400 | INVALID_IMAGE / USAGE_NOT_SUPPORTED | 损坏／类型不匹配的图、非 avatar 用途 |
| 401 | SESSION_EXPIRED | 无登录态、会话超时或已失效 |
| 403 | CSRF_INVALID | 写请求缺失或错误 CSRF；刷新令牌后重新确认提交 |
| 403 | FORBIDDEN / ACCOUNT_BANNED | 非本人头像、非管理员封禁调用、账号被封禁 |
| 404 | USER_NOT_FOUND | 目标账号不存在 |
| 429 | CODE_COOLDOWN | 同一邮箱距上次成功发码不足 60 秒；边界 60 秒可重发 |
| 429 | CODE_SOURCE_LIMIT | 同一直接来源 IP 在 10 分钟窗口内超过默认 5 次发码尝试；稍后重试 |
| 503 | MAIL_UNAVAILABLE / UPLOAD_UNAVAILABLE / DATABASE_UNAVAILABLE | 对应依赖不可用，不返回内部异常 |

安全过滤器可能优先返回 CSRF 错误，例如未登录且未带令牌的写请求返回 403；带有效 CSRF 但未登录的受保护请求返回 401。具体错误不会泄露验证码、SQL 或保护密钥。

## 上传暂定边界

A 暂时维护共享路由适配，仅支持 avatar；不承担 B 商品图或 D 评价图业务。白名单 JPEG/PNG，后缀、MIME、实际图片编码匹配，实际解码后重编码去除原始附带内容。头像上限 **2 MiB**、宽高各不超过 4096、像素总数不超过 1600 万，均为本次暂定值。请求级 multipart 上限 5 MB，业务头像限制仍为 2 MiB。

默认文件根目录为 backend 下的 `uploads`（`UPLOAD_DIR` 可覆盖），只映射 `/uploads/avatars/**`，随机文件名、用户目录绑定归属，无业务关联前也归上传者所有。读取图片同样要求登录。未被引用的上传文件暂不自动清理；上线前应补清理规则。B/D 接入时扩展共享适配，不新增竞争路由。

Postman：同目录 `CampusMarket-M01.postman_collection.json`，保留 Cookie jar，按顺序执行；发码后从本机模拟收件文件填写 collection 的 verificationCode，上传项需手工选择图片。

SMTP 模式发码仍使用原有接口和响应，不返回验证码；应到校园邮箱实际查收，不读取 Mock 收件目录。SMTP 故障返回 503 MAIL_UNAVAILABLE，不能自动回退 Mock。来源限流独立于邮箱冷却，按服务器直接看到的 remoteAddr 计数，不信任请求头伪造 IP；具体配置与部署限制见 M01 README。

## V1.2 简介增量
本人资料响应和公开资料的 `user` 新增 `bio`（字符串或 null）。`PATCH /api/v1/users/me` 除原字段外允许 `bio`，空字符串或 null 清空，最多 100 个 Unicode 码点；角色、状态、邮箱、用户 ID 仍不可修改。公开资料仍不返回邮箱、角色、状态、订单或收藏。部署新代码前必须先执行已协调编号的增量迁移。
