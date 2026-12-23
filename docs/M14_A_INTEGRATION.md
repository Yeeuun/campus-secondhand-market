# A 与 M04、M14 联调说明

## 远端契约

核对基线为 origin/zc 的 e0e9440。M13 BlockService 的 isEitherBlocked(first, second) 查询双向关系。block/unblock 在 READ_COMMITTED 事务中调用 UserDirectoryService.lockAll，按账号 ID 升序锁定双方。M05 的 create/send 在检查拉黑后执行正式操作，send 继续执行 ContactPolicy.validate 和 MessageRiskService.examine。

## M04

创建和接受待确认订单在锁定商品、相关订单、账号之后检查双向拉黑，随后才写订单和会话通知。取消、拒绝、确认完成不新增拉黑限制。账号锁与 M13 写入使用同一行且持有至事务结束，READ_COMMITTED 下等待锁后读取最新关系。通知的会话与消息锁仍在账号锁之后。

当前 ymz 未包含 M13 类。M13OrderBlockAdapter 暂时按远端公开类和方法名解析服务，缺失或调用失败时返回 503，禁止下单和接单。A 合入后建议将桥接替换为 BlockService 构造器注入，保持事务和调用顺序。需要先完成 A 的 user_block 数据库迁移。

## M14

- 保留 m14customer、frontend/src/api/m14、components/m14、composables/useAiAvailability.js 和三个页面的 M14 挂载点。
- 保留 GET /api/v1/ai/customer-service/status、POST /api/v1/ai/customer-service、POST /api/v1/ai/session-summary。
- 会话页保留当前会话 ID、商品 ID、scene=CONVERSATION、summaryEligible 和 readOnly；消息 ID 变化触发状态刷新。合并 MessagesView 时保留 A 的消息轮询、风险提示、发送和只读逻辑。
- 只读会话隐藏 AI 的咨询动作。可咨询时事件仅聚焦正式输入框，商品页仍进入正式会话流程。M05 服务负责拉黑、账号、商品状态和消息风险校验，前端不直接发送消息。
- 模型配置由 start-backend.ps1 的 deepseek 模式注入，使用 DEEPSEEK_API_KEY，模型 deepseek-flash，非思考模式，8000ms 总超时。密钥不得入库。已有人工 DeepSeek 连续问答验收通过，本轮无真实模型调用。

## 验证范围

M04 拉黑拒绝及锁顺序、相关订单回归测试和前端 M14 定向测试通过。隔离 MySQL 验证了 READ_COMMITTED 账号行锁串行化。此前验收库没有 user_block。


## 隔离集成验证

以 origin/zc 的 e0e9440 为基础，在临时 detached worktree 叠加 M04、M14 和 Gateway。聊天页仅在临时工作树中保留 A 的实现并挂载 M14。独立 MySQL 库由已有验收库只读导出表结构后建立，应用 A 的 M13、M05 草案及 M10 V011 脚本。M13 正式迁移编号仍待团队确认。

4 项 MySQL 集成测试通过，覆盖真实服务注入、双向拉黑、新单和接单拒绝、取消拒绝及完成、拉黑与下单或接单的两种事务先后顺序。使用账号锁等待与事务提交验证串行化，未观察到死锁。摘要资格 9→10 条及 500 字门槛、只读及联系方式拦截通过。前端 10 项测试和临时集成页面编译通过。AI Gateway 使用 Mock，未调用外部模型。

正式合入时仍需确认迁移编号、将临时 M13 桥接改为类型注入，并保留 A 聊天页的风险提示和只读控制。临时集成测试留在工作树，未推送临时分支。

## Sprint 2 求购导航

M11 集成后，首页客服通过命名路由 wanted 进入求购专区。路由不存在时保留首页搜索筛选引导。商品详情和会话客服继续使用原有权限及只读限制。完整集成测试结果与人工验收待办见 M14_ACCEPTANCE.md。
