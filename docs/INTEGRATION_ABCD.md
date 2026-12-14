# ABCD 整合说明

2026-12-14，本地 `codex/integration-abcd` 基于 D `lzy`（b7f519a）合入 `team/integration/abc`（13b23de）。契约来源保存在 [M02/M06/M07 对接说明](M02_M06_M07_CONTRACT.md)。本轮未连接、修改或迁移真实 MySQL，也未推送远程。

## 已接通的能力

- A 的 SecurityContext、有效账号检查、Session、CSRF 统一保护 M01–M07；D 原有认证过滤器只在 demo/d-test 生效。
- B 商品详情通过 ReviewQueryPort 读取 D 评价，昵称通过 A UserDirectoryService 获取，默认好评保留 autoDefault。A 个人主页通过 ProfileQueries.Reviews 展示收到的评价；适配器只公开必要字段。
- C 通过 B ItemTradePort 锁定商品、标记已售、取消后恢复，封面通过 B ItemQueryPort 获取；通过 A ConversationEligibilityService 检查既有会话，通知复用 A 的 M05OrderNoticeAdapter。
- B 的订单可见性与下架关闭申请分别接入 C 的 hasRelatedOrder 和 closePendingForOffShelf。
- D OrderPort 通过 C 的订单事实接口加锁，按 C 的完成时间判断 7 天期限；自动好评候选由 C 查询自己所属订单表。D 不直接访问 A/B/C 表。
- 举报目标通过 B 商品查询、A 用户目录和 C 订单事实校验；订单参与人和目标关联继续检查，不存在的举报目标返回 TARGET_NOT_FOUND。
- A 共享上传入口将 item/review 的 owner_id、usage、url、created_at 写入 upload_record。D ImagePort 调用 A UploadRecords 校验；他人图片、错误用途、无记录图片均拒绝。历史磁盘文件不会推定归属。
- 评价图片正则接受 `/uploads/yyyyMM/name.jpg`，兼容原有无月份路径；仍限制格式、数量和去重。
- 共用 ApiResponse 和一个全局兜底异常处理器，保留 D BusinessException/Page/Validation 作为兼容类型。跨模块抛出的 A/B 业务异常保留原始状态码。

## 前端

沿用 ABC 的 App、Router、登录守卫和 Axios。D 正式页面调用 `api/d.js`，复用 A 的 CSRF 刷新和会话失效处理。

| 入口 | 地址 |
|---|---|
| 订单卡片 → 评价交易 | `/orders/:orderId/review` |
| 商品详情 → 举报该商品 | `/reports/new?targetType=item&targetId=...` |
| 用户主页 → 举报该用户 | `/reports/new?targetType=user&targetId=...` |
| 订单卡片 → 举报订单 | `/reports/new?targetType=order&targetId=...` |

`demo.html` 只在 Vite 开发服务中提供独立 D 演示，不纳入正式前端构建。用 demo profile 启动后端，再在 frontend 运行 `npm run dev` 访问 `/demo.html`。

## 数据库与启动

新建隔离联调库时，按 `database/migrations/drafts/` 中 V001–V009 顺序准备：

| 脚本 | 归属和作用 |
|---|---|
| V001–V005 | A：用户、验证码、消息、简介、通知与时间戳 |
| V006 | B：商品、图片、收藏 |
| V007 | C：订单整合草案，来源于 C 本地订单 schema，时间精度统一 DATETIME(6) |
| V008 | D：评价、举报和举报去重锁表 |
| V009 | A：共享上传记录 |

这些编号尚未冻结，仅供新的联调库评审使用。不要在同一库同时重放根目录 D 历史 V001/V002 与草案 V008，也不要执行 C 的 01_mock_dependencies.sql。已有库先核对表、版本、约束和数据，再制定增量；本轮保留所有历史脚本且不执行 SQL。

后端仍使用 DB_URL、DB_USERNAME、DB_PASSWORD、M01_VERIFICATION_SECRET，邮件按 README 配置。`M04_ORDER_ENABLED` 默认 true；关闭时订单返回原有 503，D 的订单依赖也失败关闭。`D_SCHEDULER_ENABLED` 默认 false，完成迁移后设为 true 才扫描自动好评。上传目录统一设置 UPLOAD_DIR。

## 验证

- 后端完整 Maven test：166 项，115 项成功，51 项按现有条件跳过，0 失败。跳过项包含需显式配置的 MySQL/SMTP 验收，不代表这些环境已通过。
- ABCDIntegrationTest 6 项使用隔离 H2 和真实 A/B/C/D 服务：真实认证/CSRF、月份路径上传与评价展示、越权/用途校验、举报目标与订单权限、自动好评幂等、会话→下单→接单→双方完成→评价和系统通知。
- 前端 ABC Node 测试 21 项和 D Vitest 测试 7 项通过，Vite 生产构建成功。
- 可运行 Spring Boot JAR 打包成功；独立 D demo 浏览器端到端测试 1 项通过（上传→评价→列表→举报，含移动端布局）。此项不代表真实 ABCD 浏览器业务验收。
- 测试专用 d-test profile 隔离 D 夹具；Mockito 使用子类 mock maker 和反射访问器，避免 Windows 动态附加 JVM 的权限阻塞。

## 保留边界

E 的分类、审核、后台处置及全局封禁编排未在本轮实现；C 的管理员取消商品恢复策略保留失败关闭。未完成真实 MySQL、SMTP 及真实浏览器 ABCD 全流程验收。公开部署前仍需团队冻结迁移和这些跨模块契约。
