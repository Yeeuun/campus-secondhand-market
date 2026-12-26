# M10 统一 AI 审核联调

本轮依据 Sprint 2 SRS V2.6。联调库先执行 V011，再执行
`database/migrations/V013__m10_conversation_risk_delivery.sql`。该表归 M10 所有，
覆盖商品、举报和对话预警。回退代码时可保留审核记录，删除表会同时删除预审历史。

## A、B、D 接入

注入 `com.campusmarket.m10audit.AiAuditIntake`，在各自原有写事务内调用：

| 模块 | 目标类型和 ID | sourceKey |
| --- | --- | --- |
| B / M02 | `Target.item`、商品 ID | 本次发布或编辑的稳定版本标识 |
| D / M07 | `Target.report`、举报单 ID | 同一次举报提交的稳定标识 |
| A / M05 | `Target.conversation`、会话 ID | 命中规则后的风控事件标识 |

同一目标和 `sourceKey` 只处理一次。事务回滚时不启动审核。入参只传业务所需的
脱敏片段，剔除真实姓名、校园邮箱和会话凭证，图片只传安全的内部引用。
模拟模型返回固定结果，源图文和对话片段不写入 M10 数据表，也不发送到网络。

A 可监听 `AiAuditIntake.ConversationRiskDetected`，在自己的消息模块中更新会话风险提示。
事件在高风险结果入库后发出，监听端按 `sourceKey` 幂等处理。A 侧仍负责风控触发条件、
上下文取样、冷却时间、通知展示及 M13 联动。该事件不执行禁言、封禁或其他强处罚。

## 本地验证

- 后端 `M10_LOCAL_MODEL_MODE` 支持 `success`（默认）、`failure` 和 `timeout`。
  第三种会触发实际的 8 秒超时。超时或模型异常后状态为 `degraded`，后台显示「待人工复核」。
- 管理端默认 HTTP 模式读取 `GET /api/v1/admin/ai-audits`。本地纯前端演示使用
  `VITE_ADMIN_API_MODE=mock`。A、B、D 接入前，HTTP 队列不会由用户业务自动产生数据。
  打开队列时每 3 秒刷新一次。接口返回 `AI_AUDIT_SCHEMA_MISSING` 时，先在当前连接的库执行
  V011，再点击页面的「重新连接」。
- 商品审核与举报处置复用 M08 现有接口和审计。对话预警通过
  `POST /api/v1/admin/ai-audits/{id}/review` 提交 `decision`（`confirmed` / `dismissed`）
  和 `reason`，同一事务记录复核人和审计，重复裁决返回冲突。
- 进程重启后，已入库但超过时限未完成的记录会转人工复核。提交回调到任务入库之间有短暂的
  进程内窗口，联调环境若在这段时间停机，需要以同一 `sourceKey` 重送事件。

## 高风险事件投递

新产生的高风险对话结果和待投递标记通过同一条 SQL 提交。M10 每 2 秒扫描到期事件。
监听器抛错时至少 15 秒后重试。已提交的待投递事件在进程重启后继续扫描。
M05 使用同步监听器和独立事务，监听返回后 M10 才标记完成。
监听成功后、标记完成前发生停机时可能重复发布，M05 按会话和 sourceKey 幂等处理。
V013 不会为升级前的旧记录补发。首次写入审核记录前的进程内提交窗口仍存在。
