# 数据库目录

项目数据库目标为 MySQL 8.x。所有表结构变更应通过 `migrations/` 中有序的版本脚本提交，避免各成员手工改共享库造成结构漂移。

当前尚未冻结完整物理表结构，因此此目录先定义迁移流程，不预造 A–D 所有者的表字段。表设计需以 Sprint 1 SRS 和软件设计说明书为依据，由数据表主责模块确认后再落 SQL。

## 迁移规则

- 文件名采用 `V001__short_description.sql`、`V002__short_description.sql` 的顺序格式。
- 已应用迁移不可直接改写；修正用新版本迁移。
- 每个迁移说明影响模块、回滚/兼容考虑和验证方式。
- 建表时为外键、唯一约束、状态查询和分页排序补齐索引。
- 本地开发数据放在单独的 seed 脚本中，不写入生产迁移。
- `.env`、数据库密码和真实师生数据不得提交。

## 首批表的归属建议

| 表 | 主责 | 协作说明 |
|---|---|---|
| `user`、`conversation`、`message` | A | E 封禁流程通过 A 的业务服务修改账号与会话 |
| `item`、`item_image`、`favorite` | B | 管理强制下架由 B 的商品业务方法执行 |
| `trade_order` | C | E 介入取消由 C 的订单业务方法执行 |
| `review`、`report` | D | E 读取/处理举报时调用 D 的服务 |
| `category`、`audit_log` | E | 分类与后台审计由 E 维护 |

精确字段、约束和迁移脚本经团队评审后再追加。

## 团队访问约定

Java 后端统一使用 Spring JDBC（JdbcTemplate）。每位成员连接自己的本机 MySQL 数据库；建表和变更通过 migrations/ 中的版本化 SQL 共享。完整配置与执行说明见 [docs/DATABASE_ACCESS.md](../docs/DATABASE_ACCESS.md)。

## D 模块当前脚本

本机库名统一为 `campus_market`；连接变量为 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。

| 顺序 | 文件 | 前置条件与影响 |
|---|---|---|
| 1 | `migrations/V001__d_review_report.sql` | 新建 D 所属 `review/report/report_guard`，不创建 A/B/C 表 |
| 2 | `migrations/V002__d_shared_foreign_keys.sql` | A/B/C 的 `user/item/trade_order` 已存在，字段类型/表名经确认，再添加外键 |

这两份脚本从原 database 根目录移入 migrations，SQL 内容未改写。已在本机执行过旧路径脚本的成员，不要因路径变化重新执行。编号目前基于 main 尚无业务 SQL 的状态；合并其他成员迁移时应共同确认全局执行顺序和版本冲突。

兼容与回滚：V002 外键要求有符号 BIGINT 和无孤立数据；执行前备份并检查引用。回滚时先移除 V002 新增外键，再处理 D 表；删除 D 表会丢失评价与举报，不作为自动回滚。验证时检查表、唯一约束、索引与外键，并在独立测试库运行 D 的并发/去重回归。

演示 H2 schema/data 放在 `backend/src/main/resources/demo/`，仅 demo/test 加载。MySQL 专项测试用 A/B/C 最小夹具放在 `scripts/mysql-test-fixtures.sql`，不可当作正式生产迁移。当前没有生产 seed 数据，也没有自动迁移工具。
