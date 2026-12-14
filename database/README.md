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