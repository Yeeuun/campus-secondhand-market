# D 模块联调说明

## 依据与边界

依据 `Campus_Secondhand_Sprint1_SRS_V1.0_Baseline (1).docx` §4.6、4.7，以及 `一期软件设计说明书.docx` 的数据、接口、定时任务及上传补充约定。旧稿的五星评分、30天评价不采用。

M06/M07 已实现；D 不接管校园邮箱登录、商品发布、订单流转或后台处罚。E 通过同一 `report` 表和 `com.campusmarket.m07report.service.ReportQueue` 保存处置结果，不复制另一份举报。没有用户查看后台举报队列的 REST 入口。

演示专用：`GET /demo/orders` 返回当前账号参与的订单及实际评价资格；`POST /demo/orders` 需演示买卖方Session和CSRF，新建已完成的演示订单，供重复测试。两接口只在demo启用，正式integration配置不注册，C无需实现或接入这两接口。

## 后端装配方式

M06/M07 源码已经合入公共单体骨架，分别位于 `com.campusmarket.m06review`、`com.campusmarket.m07report`，按 controller/service/dto/entity/repository 分层。统一入口为 `com.campusmarket.CampusMarketApplication`，Maven 坐标与 main 保持 `com.campusmarket:campusmarket-backend:0.1.0-SNAPSHOT`，Spring Boot 3.5.16。

统一运行产物为 `campusmarket-backend-0.1.0-SNAPSHOT.jar`。不再通过独立 D 依赖 JAR 或 D 启动器接入。HTTP 响应统一使用 `com.campusmarket.common.ApiResponse`。

`common.config` 的条件默认 Bean 通过 Boot 自动配置延后装配，团队提供同类型接口 Bean 即可替换，无需 `@Primary`。`demo/test` 中提供操作夹具表的适配器；integration/production 中必须委托对应模块的 Java Service。缺少身份、订单或目标校验服务时返回 `503 AUTH_ADAPTER_REQUIRED / ORDER_ADAPTER_REQUIRED / TARGET_ADAPTER_REQUIRED`，不会直接访问其他模块的所属表。

接口位置：

- A：`com.campusmarket.common.security.ActorPort`。
- C：`com.campusmarket.m06review.service.OrderPort`，返回 `m06review.dto.OrderSnapshot`。
- B/A 上传：`com.campusmarket.m06review.service.ImagePort`。
- A/B/C 举报对象校验：`com.campusmarket.m07report.service.TargetPort`。
- E：`com.campusmarket.m07report.service.ReportQueue`，DTO/实体位于各自模块。

数据库事务使用同一 DataSource/事务管理器。不能把 `OrderPort.lock()` 实现成不带数据库锁的远程 HTTP 查询；该方法必须在调用方事务中锁定共享订单行。若团队改成多服务，应重新设计一致性方案。

## A：身份及个人主页

演示/测试 `ActorPort` 从 Session 读取数值类型 `userId`，查询夹具 `user(id,status)`，仅 `active` 可操作。正式环境由 A 的 Service 实现同等身份、账号状态与 CSRF 校验。不会读取请求中的作者 ID 或模拟请求头。Session 键通过 `d.session-user-key` 配置；CSRF Session 键通过 `d.csrf-session-key` 配置，默认 `csrfToken`，写入头为 `X-CSRF-TOKEN`。

如果 A 使用 Spring Security 或不同的主体对象，请提供 `@Bean ActorPort` 实现 `requireUser(request)` 和 `requireCsrf(request)`，与 A 的封禁规则一致。D 没有创建生产登录、发放生产令牌的接口。

个人主页接入 `ReviewList` 的 `userId`，查询的是收到的全部评价。返回数据只含业务 ID，不含邮箱或登录凭据。昵称/头像可由 A 通过用户公开资料做展示扩展，当前组件显示“同学 #ID”。

## B：商品详情与共享上传

商品详情接入 `ReviewList :item-id="itemId"`；商品举报接入 `ReportForm target-type="item" :target-id="itemId"`。

图片上传契约严格沿用设计稿：`POST /api/v1/uploads`，multipart `file` 和 `usage=review`，一次一张；201 响应 `data={"url":"/uploads/uuid.png"}`。D 正式运行不注册这个共享上传接口，避免与 B/A 冲突。

B/A 必须提供 `@Bean ImagePort`，核实每个 URL 的存储记录、上传人及 `usage=review`。默认 integration 适配器在有返图时返回 `503 UPLOAD_ADAPTER_REQUIRED`，不会跳过归属校验。身份和订单 Service 接入后，纯文字评价可先联调。URL 当前建议规范 `/uploads/[A-Za-z0-9_-]+.(jpg|jpeg|png)`；若共享存储采用子目录或对象存储，双方需一起修改 URL 规范和校验测试。

demo 上传真正检查 JPEG/PNG 解码、后缀、20MP像素上限，独立目录保存并登记归属；每张5MB仅为演示参数。前端最多3张，失败项可单独重传，不丢成功图片和文字。

## C：订单与评价入口

演示/测试 `OrderPort` 读取夹具 `trade_order`：`id,item_id,buyer_id,seller_id,status,completed_at`。状态为 `completed` 且完成时间非空才可评价；被评价人和商品由订单推导。正式环境由 C 的订单 Service 提供 `OrderPort` Bean，不从 D 的 Repository 查询 C 的表，也不修改前端请求以传入身份。

`OrderPort.overdueIds(cutoff,afterId,limit)` 必须按 ID 升序返回已完成、到期的订单 ID，D 的 `fillOverdue` 判断并补齐缺失评价。C 的正式实现只查询自己的订单表，不需要读取 D 的 review 表。正式环境接入 C 后需设置 `D_SCHEDULER_ENABLED=true`（默认关闭）；demo 默认开启。扫描周期默认60000ms、批量100，可配置 `d.scheduler.delay-ms/batch-size`。每笔订单独立事务，失败日志含订单ID，下轮重试，游标继续前进。

订单详情调用新增辅助接口 `GET /api/v1/reviews/eligibility?orderId=100`，只允许订单参与人查询。返回 `canReview/reason/deadline/review`，供按钮状态使用；最终提交仍以后端校验为准。

```vue
<ReviewForm :client="dClient" :order-id="order.id" @submitted="reloadOrder" />
```

## E：后台举报处置

注入 `com.campusmarket.m07report.service.ReportQueue`：

```java
Page<Report> pending(String status, int page, int pageSize);
Report resolve(long reportId, String status, String resolution);
```

`status` 建议 `pending/processed/rejected`。`resolve` 只接受 `processed/rejected` 和非空处置说明（≤500字）。E 的服务须在管理员鉴权后，在同一事务中调用此方法、执行必要处罚并追加审计记录。`resolve` 使用 REQUIRED 传播参与 E 的事务；E 后续审计失败需整笔回滚。D 不提供绕过 E 的 `/admin/reports` 实现，也不会因为举报自动下架或封禁。

举报针对 `item/user/order`。举报订单必须为参与人的订单；可选关联订单必须真实且与对象相符。相同举报人、对象类型、对象ID在24小时内复用原举报，保留原始时间、原因和处理结果；第二次不重开已处理记录。`report_guard` 为技术锁表，每个举报人+对象保留一行，不属于新增业务功能；运行中不要删除这些锁行。

## REST 与前端约定

接口前缀 `/api/v1`；统一 `{"code":"OK","message":"操作成功","data":...}`。写入取 Session 身份，不接受 `fromUserId/toUserId/reporterId` 等额外字段。未知 JSON 字段拒绝，避免字段拼错后悄悄忽略。

`GET /reviews` 必须且只能传 `itemId` 或 `userId` 一个。分页 `page` 从1开始，`pageSize` 1～100，返回 `items,total`，按创建时间与ID倒序。`POST /reviews` 和 `/reports` 成功均为201，包括重复举报复用；重复评价409。

```js
import { createDClient, ReviewForm, ReviewList, ReportForm } from './d-module.js'
const dClient = createDClient({
  getCsrfToken: () => auth.csrfToken,
  onAuthExpired: () => auth.openLogin(),
})
```

`client` 可注入团队统一客户端；组件调用 `eligibility/submitReview/reviews/uploadReviewImage/submitReport`。组件均发出 `error` 事件；成功提交发出 `submitted`。父页面在用户切换时用用户ID作为 key 重新挂载，避免旧身份表单复用。`ReviewList` 支持 `refreshKey` 触发重新查询。

400 `INVALID_INPUT/INVALID_IMAGE`；401 `SESSION_EXPIRED`；403 `FORBIDDEN/CSRF_INVALID`；404 对象不存在；409 `REVIEW_EXISTS/REVIEW_EXPIRED/ORDER_STATE_CONFLICT/DATA_CONFLICT`；503 `AUTH_ADAPTER_REQUIRED/ORDER_ADAPTER_REQUIRED/TARGET_ADAPTER_REQUIRED/UPLOAD_ADAPTER_REQUIRED/UPLOAD_UNAVAILABLE/TRANSACTION_RETRY`。前端不自动重试写操作。

## 数据部署

生产 MySQL8.0+，数据库名 `campus_market`；通过 `DB_URL/DB_USERNAME/DB_PASSWORD` 配置。先执行 A/B/C 已确认的表，再执行 `database/migrations/V001__d_review_report.sql`，确认共享表命名/字段类型后执行同目录 V002。V001 不创建或改写其他成员的表；两份迁移只执行一次。review.images 是 MySQL JSON，全部文字字段采用 utf8mb4，200字按 Unicode code point 校验。

外键禁止直接删除仍有关联的订单/商品/用户；账号和商品状态通过现有业务状态更新。团队必须约定硬删除策略。C 应提供 `(status,completed_at,id)` 索引（设计稿已建议），D 迁移不擅自改 C 的表。

## 尚需团队冻结的口径

以下是本实现的明确建议，并非文档已经冻结的细节：

- 包名已经按公共骨架统一；camelCase 字段、Session 键、CSRF 头/令牌获取方式、物理表名仍需与对应模块确认。
- 新增评价资格辅助接口；举报状态/原因枚举（原因暂用旧稿列举的虚假信息、违禁物品、辱骂骚扰、交易纠纷、其他；机器值见 OpenAPI）。交易纠纷必填关联订单沿用旧稿的约束，需团队确认。
- “7个自然日”的截止瞬间：当前采用北京时间 `completed_at + 7天`，到达截止瞬间关闭人工入口并允许默认好评；需需求负责人确认是否改为第7天结束。
- 返图单张大小、压缩策略、上传URL格式。正式设计稿尚待评审，demo 的5MB不能当作正式规则。
- `review/report` 新字段与索引由 D 维护；report_guard 是为并发合并增加的技术表，需要数据库负责人接受迁移。

## 首轮联调完成标准

两浏览器以买卖双方登录团队系统：C 完成订单 → 双方分别评价 → B 商品详情与 A 个人主页显示真实数据；非参与人403；共享上传成功及失败重试；E 处理真实举报并写入审计；封禁账号不能读写 D 接口；MySQL 同时提交只产生一条评价/举报；应用重启后补默认好评。当前分支的外部模块仍为骨架，公共入口与演示测试通过不代表真实团队集成验收完成。
