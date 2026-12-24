# M04 MySQL 复现记录

基线 origin/ljy 4006eb8，正式 ymz 1bb5cad。独立工作树运行，复制本轮三个测试修复，AC 测试仅调整专用库名。

使用新建的两个测试库，按 local-setup/00_schema_all.sql、block-fixture.sql、cd-fixture.sql 初始化，并插入测试分类。实际执行 24 条，通过 24，失败 0，错误 0，跳过 0。

| 测试类 | 通过 |
|---|---:|
| CBarrierMySqlTest | 19 |
| ACOrderBlockMySqlTest | 3 |
| AccountBanOrderMySqlTest | 1 |
| CompletedOrderMySqlTest | 1 |

CBarrier 使用不涉及商品发布订阅的测试桩和无拉黑场景端口，订单锁、事务、通知故障及锁等待观测均保留。AC 测试使用真实拉黑服务。旧测试夹具缺少订阅与拉黑端口，旧 CD 库使用独立标记结构；原 24 项依赖未入库的本机建表和权限设置。此次只对新库授权，锁观测 SELECT 已撤销。

本次按初始化脚本所列 SQL 顺序手动初始化并运行相同 Maven 命令。初始化及运行脚本提供交互式复现入口。未调用真实 AI。
