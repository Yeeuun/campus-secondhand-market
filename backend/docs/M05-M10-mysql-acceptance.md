# M05 / M10 真实 MySQL 验收记录

2026-12-18，需求基线 V2.4。历史 MySQL 验收代码为 853e455，目标仅为 campus_market_cross_test。独立库备份后执行 V011 和 M05 草案。M05 正式编号待协调，原业务库未操作。

## 已通过

真实 HTTP、Session、CSRF 和 MySQL 主批次 44/44 通过。逐项见 [Excel 导入表](../../docs/Sprint2-A-acceptance-cases.csv)。

| 检查 | 预期及实际 |
| --- | --- |
| 普通消息 | HTTP 200，无额外审核 |
| 硬拦截 | HTTP 400，未保存违规原文 |
| 软词及高频 | HTTP 200，审核 high，双方各有风险提示 |
| 审核来源 | 会话 ID 和稳定 sourceKey 匹配 |
| 冷却 | 不新增审核 |
| 拉黑 | HTTP 409，不新增审核 |
| 并发发送 | 10 次 HTTP 200，一条事件和审核 |
| 时间窗口 | 排除 61 秒前消息，后续命中 |
| 模型失败、超时 | 分别 3 次 HTTP 200，消息保留，审核 degraded，无高风险提示 |

失败与超时采用 LocalAuditModel。原始记录位于本机 backend/target 下的 m05-m10-http-result.json、m05-failure-result.json、m05-timeout-result.json，不随文档提交。

此前浏览器已检查普通气泡、黄色风险提示及刷新后提示保留。恢复 success 模式后，/api/v1/health 返回 HTTP 200、UP，前端 5173 返回 HTTP 200。

## 专项复核

使用 campus-test 登录路径确认 DATABASE() 为 campus_market_cross_test。真实 MySQL 专项 SQL 返回 5/5 PASS，退出码 0。首次执行因客户端字符集不匹配失败，指定 utf8mb4 后重试通过。

| 检查 | 结果与证据 |
| --- | --- |
| 数据库与合成会话 | PASS，确认独立库及测试会话 |
| 审核唯一约束 | PASS，重复插入后仅 1 条 |
| 提示唯一约束 | PASS，重复插入后双方共 2 条 |
| 回滚审核 | PASS，回滚后对应审核为 0 条 |
| 回滚消息及提示 | PASS，回滚后对应消息和提示为 0 条 |

SQL 合成数据在同一事务中回滚，可能消耗自增 ID。SQL 验证数据库约束，未调用 Java 监听器或模型。H2 应用层定向回归 58/58 通过。

用户本机执行专项脚本后，已核对 Surefire XML 和文本报告。M05MySqlAuditAcceptanceTest#privacyDuplicateAndRollback 实际执行 1 项，失败 0、错误 0、跳过 0，耗时 0.999 秒，报告时间 19:14:05。

| 专项 | 断言及结果 |
| --- | --- |
| 隐私 | 捕获本地模型实际入参，合成姓名、邮箱、手机号、凭证均不出现；审核摘要同样不含这些标记，PASS |
| 重复 | 同一 sourceKey 提交两次，仅一次模型调用及审核事件、1 条成功审核；重复调用监听器后双方共 2 条提示，PASS |
| 回滚 | 消息写事务回滚后，对应审核记录和风险提示均为 0，PASS |

应用层专项使用真实 MySQL 和本地模拟模型，直接验证组件调用与事务边界。完整 HTTP 隐私链路未单独验证。M10 表不保存原始送审文本。测试保留一条合成审核记录，消息及提示探针回滚。

证据位于本机 backend/target/surefire-reports/TEST-com.campusmarket.m10audit.M05MySqlAuditAcceptanceTest.xml 和同名文本报告。JDBC 不直接支持 mysql login-path，交互脚本通过本机输入独立库账号及密码，不读取 DPAPI。

M10 审核入库和 M05 风险提示写入是独立断言。事件丢失及补偿由 E 负责，目前不保证可靠投递。V2.4 已确认 60 秒、3 次、5 条普通消息和 300 秒冷却的默认值。测试使用 LocalAuditModel，未验收外部大模型语义识别。

## V2.4 定向复核

按第 8 章 TC-P2-10-* 追踪 FR-P2-10-04、BR-P2-10-03 至 06。发现风险提示被计入未读，已按事件键排除 m05-risk 提示，保留普通订单系统通知的未读逻辑。

| 边界 | 证据 | 结果 |
| --- | --- | --- |
| 单次软命中、连续普通消息、冷却期硬拦截 | MessageRiskIntegrationTest#singleSoftAndFrequentNormalMessagesDoNotSubmitDuringCooldown | H2 通过 |
| 风险提示不计未读、不入上下文，订单通知仍计数 | MessageRiskIntegrationTest#riskNoticesAreExcludedFromUnreadAndContext | H2 通过 |
| 同发送者统计、会话级冷却 | MessageRiskIntegrationTest#softHitsAreCountedPerSenderAndCooldownIsPerConversation | H2 通过 |
| 最近五条长消息与长度限制 | MessageRiskIntegrationTest#contextRetainsFiveRecentOrdinaryMessagesWithinTheLengthLimit | H2 通过 |
| 本地黄色提示独立于送审冷却 | frontend/tests/m05.test.js | 定向 6/6 通过 |

历史 MySQL 44/44 和 Java 专项 1/1 发生于本轮修正之前。本次完成 H2、前端定向复测及 MySQL 只读谓词检查，未重新执行全量验收。长上下文现为各条消息分配字符预算，避免默认长度限制挤掉较早的选中消息。

修正后使用 campus-test 对独立库只读核对：8 条持久化风险提示，按新未读过滤谓词命中 0 条，其他系统通知 21 条。该查询验证 MySQL 谓词，不代表 HTTP 回归。风险检测需在迁移完成后显式启用 m05.risk.enabled。

## 来源与交付

本地 zc 为 853e455，前一提交 dd7ba24，领先 upstream/zc 两个提交。M10 来自 upstream/wyw-e-admin 的 1ed255d；M10 后端及 V011 文件与该提交一致。已 Fetch 的 integration/abc 为 87193c3，integration/ab 为 588da1e，lzy 为 78b3546；integration/abc 和 lzy 尚不包含 1ed255d。

交付前与团队确认包含 M10 的公共基线及 V011、M05 编号归属。若需集成，先检查三方差异，保留 M13/M05 修改并运行回归，由团队按约定合入公共分支。当前不合并、不 Push。
