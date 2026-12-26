# M09 V2.7 举报成立扣分验收

执行日期：2026-12-23，北京时间。需求：FR-P2-09-01～05、BR-P2-09-01～04。

## 环境与迁移

- MySQL 8.0.44，`127.0.0.1:33080/campus_market_m07_http`，沿用前次 M07 的本地联调库；未修改 3306 实例或团队共享库。
- 迁移前完整备份保存在 `database/backups/campus_market_m07_http_before_v015.sql`，该目录不提交 Git。
- 已执行 `database/migrations/V015__m09_credit_rules_v27.sql`，核对 `ck_credit_reason` 为 V2.7 四种原因码。
- 迁移保留原有 2 条评价流水，delta 合计仍为 +4；原用户 1～4 的分数仍为 100、102、100、102。
- 当前会话开始时没有运行中的后端，已启动新构建于 `http://127.0.0.1:8080`，`/api/v1/health` 返回 UP。使用 dev 配置、本地模拟邮件及本地模拟审核，订单模块启用，自动评价任务关闭。

## 真实 HTTP 结果

脚本：`node scripts/verify-m09-credit-http.mjs`。脚本固定连接以上本地联调库，只追加合成账号、商品和订单；通过验证码登录、Session、CSRF、举报提交及管理员裁决接口执行业务。管理员身份仅授予新建合成账号，不更改原用户角色。

本次举报人 5、被举报卖家 6、验收管理员 7；卖家初始 100 分。

| 举报 ID | 类型 | 裁决 | 实际 delta | balance | 流水原因 |
| --- | --- | --- | --- | --- | --- |
| 3 | 虚假信息 false_information | 成立 | -10 | 90 | violation_penalty |
| 4 | 站外引流／诈骗风险 offsite_fraud | 成立 | -20 | 70 | violation_penalty |
| 5 | 恶意爽约 no_show，关联订单 3 | 成立 | -10 | 60 | no_show_penalty |
| 6 | 其他 other | 驳回 | 无流水 | 60 | 无 |

每条举报重复提交时复用相同主单 ID；每次裁决后重试均返回 409，分数和流水数量不变。每条举报只有一条裁决审计。前三件商品已下架，驳回的商品仍在售。

卖家通过 `/api/v1/users/me/credit-logs` 查询到 3 条本人明细，倒序 delta 为 -10、-20、-10。独立 SQL 核对 `100 + SUM(delta) = 60 = user.credit_score`。信誉摘要为 60 分、“信用良好”、lowCredit=false。

结构化证据：[M09-credit-v27-mysql-result.json](../backend/docs/M09-credit-v27-mysql-result.json)。上述合成记录保留在联调库供复核；脚本再次运行会创建新记录，ID 随之变化。

## 自动验证

- 后端全量测试：530 项，415 项通过、115 项按环境条件跳过，0 失败、0 错误。
- 随后单独启用 `CreditMySqlTest`：24 项真实 MySQL 用例全部通过，无跳过。覆盖并发重试防重、实际 delta 截断、隐藏重算、审计失败回滚、评价计分失败回滚及 HTTP 权限；在随机临时库运行 V008、V010、V015，结束仅删除该临时库。
- 正式服务的 `Sprint2ContentGovernanceTest`：13 项通过，包括 7 类举报固定扣分、驳回无流水、扣分失败回滚举报状态／商品处置／审计，以及用户与订单举报的扣分对象。
- 前端常规测试 57 项、信誉组件测试 12 项全部通过；前端生产构建成功。
- 后端打包首次因离线缓存缺少插件依赖中断；补齐依赖后 `mvn -DskipTests verify` 成功，运行的后端使用该构建。

运行 MySQL 专项时设置 `M09_MYSQL_TEST_SERVER=jdbc:mysql://127.0.0.1:33080/` 及本机测试凭据，再执行 `mvn -Dtest=CreditMySqlTest test`。不要对已迁移的库重复执行 V015。
