# E/C 真实 MySQL 联调结果

2026-12-14，以 C 的 integration/m04-adapter / c29208d 联合 E 代码完成验证。本次修复、E 接入、测试脚本及结果保存在 feature/e-admin，联合编译仍依赖该 C 基线。

## 两项失败的根因与修复

1. M01IntegrationTest 的商品图片上传用例仍要求 usage=item 返回 400，但 A/B 集成后已支持该用途，应返回 201。更新预期，并保留损坏图片、未知 usage、头像所有权和匿名读取的拒绝检查。扩展用例还发现 B 的 INVALID_IMAGE 异常经过 A UploadController 时落入全局 500。新增 UnifiedUploadExceptionHandler，仅作用于这个共享上传 Controller，保留 B 的 HTTP 状态、错误码和消息。
2. 公开主页测试沿用未接入商品模块的预期 NOT_INTEGRATED，并且测试库仅有 M01 表。正式 ProfileItems 已调用 B 的 ItemService，因缺少 item/item_image 表返回 DATABASE_UNAVAILABLE。补齐 H2 测试表、创建实际商品，并断言 AVAILABLE 商品卡片、空的历史已售列表及敏感字段过滤。没有改变生产数据库异常的失败语义。

测试与测试表改动保存于 docs/m01-ab-test-fixes.patch，已在未修改的 c29208d 上执行 git apply --check。生产异常映射代码直接保存在 backend/src/main/java/com/campusmarket/integration/ab/UnifiedUploadExceptionHandler.java。联合验证目录已应用这些修改。

## 回归结果

- 原 42 项定向回归全部通过。
- 扩大到 M01 匹配测试、OrderAdminIntegrationTest 和 M02OrderAdaptersTest，共 92 项，无失败或错误，66 项执行通过，26 项按原环境条件跳过。
- E 前端构建在本次单笔取消接入后通过。

## 真实环境

联调源码位于本仓库 .image-diagnosis/m04-e-validation/source，为 C 基线导出后覆盖 E 模块和本次修复的独立目录。后端仅监听 127.0.0.1:8081，启用 m04.order.enabled=true、dev 和模拟邮件，定时自动完成任务的初始延迟延后到一天，避免干扰合成订单。

数据库为本机 MySQL 8.0.40 的 campus_market_ce_1214。新建 ce_1214@localhost 测试账号，仅授予该库权限，凭据使用本机 DPAPI 文件保存且没有提交。A/B 使用各自 V001–V006 草案，C 使用 local-test/m04/02_trade_order.sql，E 使用自己的 category/audit_log 迁移。这些只应用于新建测试库，没有把草案作为全组冻结迁移，也没有修改 campus_market 或现有 8080 服务。

123 项真实 HTTP/MySQL 断言全部通过。全量断言列表见 worklog/2026-12-14-ce-mysql-results.json。

| 场景 | 结果 |
|---|---|
| 实际验证码登录、Session、CSRF、管理员身份 | 通过 |
| 匿名、普通用户、缺失 CSRF、参数非法及不存在订单 | 返回契约错误，无非法写入 |
| 待确认订单取消 | cancelled/admin，商品保持在售 |
| 待交易订单取消，卖家和商品正常 | B 恢复商品在售 |
| 管理员下架、卖家已封禁或图片缺失 | 商品保持或转为下架，不错误恢复 |
| 已完成、已拒绝、已取消订单和重复取消 | 409，记录和通知不重复变化 |
| 实际 M05 通知 | 每次成功取消写入买卖双方各一条 ADMIN_CANCELLED 系统通知，双方通过消息接口各自可读 |
| 实际审计 | 5 次成功取消生成 5 条 ORDER_CANCELLED，操作者均为真实管理员 910001，伪造 actorId 不生效 |
| 第二条通知写入失败 | 500，订单、商品、会话、第一条通知及审计全部回滚 |
| 审计写入失败 | 500，订单、商品、会话及双方通知全部回滚 |
| 真实公开主页 | 200，读到实际商品，邮箱和角色不公开 |
| 真实共享图片上传 | 有效商品图片/头像 201，损坏商品图片 400 INVALID_IMAGE |

失败注入采用隔离库的两条触发器，仅匹配合成订单 ID 或特定测试理由。由于本机启用 binlog，由现有 Navicat 管理连接创建，没有调整 MySQL 全局安全设置。

## 复现文件

- scripts/Initialize-M08CMySql.ps1，在空的上述隔离库中，按 IntegratedSource 指定的 C 导出目录加载 A/B/C/E 表结构和合成数据。
- database/local-test/m08-ce/seed.sql，合成管理员、买卖双方、分类、商品、订单及图片数据。
- database/local-test/m08-ce/failure-injection.sql，由本机管理连接在隔离库创建回滚检查触发器。
- database/local-test/m08-ce/reset-fixtures.sql，仅清理上述专用测试库的合成数据，保留表和触发器。重跑前执行该文件后再执行 seed.sql。
- scripts/Test-M08CMySql.ps1，IntegratedBackend 指向联调目录的 backend，使用 MYSQL_PWD 中的隔离库凭据，自动登录并执行 123 项断言，可通过 ReportPath 保存不含凭据的报告。

## 保留与剩余范围

保留 8081 联调服务、独立测试库、合成数据和失败注入触发器，方便复查。验证中使用模拟邮件验证码，真实 SMTP 投递未验证。现有 E 页面没有新增订单处置表单，本次通过结论为真实 HTTP 与数据库链路。封禁批量取消、全局预锁以及并发死锁测试仍待 A/B/C/E 共同冻结方案后开展。
