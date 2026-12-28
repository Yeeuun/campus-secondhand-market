# 数据库与持久层协作规范

## 团队统一方案

- 数据库：MySQL 8.x。开发环境使用每位成员本机运行的 MySQL 实例，数据库名统一为 `campus_market`。
- Java 持久层：Spring JDBC，使用 `JdbcTemplate`；模块仓储类只访问本模块拥有的数据。
- 数据库结构：使用 `database/migrations/Vxxx__description.sql` 维护版本化 SQL。当前先按编号由团队成员手动执行，不假定已配置自动迁移工具。
- 各模块不得直接读写其他模块的表；跨模块业务通过模块 Service 契约调用。

## 模块数据归属

| 负责人 | 模块 | 当前规划的数据 |
|---|---|---|
| A | M01、M05 | `user`、`conversation`、`message` |
| B | M02、M03 | `item`、`item_image`、`favorite` |
| C | M04 | `trade_order` |
| D | M06、M07 | `review`、`report` |
| E | M08 | `category`、`audit_log` |

表名和字段仍以团队确认后的软件设计文档与迁移脚本为准。模块负责人只维护自己负责的数据；不要通过 `JdbcTemplate` 绕开其他模块的 Service 修改其表。

## 本机开发配置

每位成员在本机启动 MySQL、创建 `campus_market` 数据库和本地开发账号，再设置以下环境变量。密码只保存在本机，不提交到仓库。

使用本机 MySQL 管理账号执行一次：

```sql
CREATE DATABASE IF NOT EXISTS campus_market
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'campus_market'@'localhost'
  IDENTIFIED BY 'replace-with-a-local-password';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX
  ON campus_market.* TO 'campus_market'@'localhost';
```

把示例密码换成自己本机的值，并将同一个值设置到 `DB_PASSWORD`。若已有本地数据库账号，可直接在环境变量中使用已有账号。

```powershell
$env:DB_URL = "jdbc:mysql://127.0.0.1:3306/campus_market?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai"
$env:DB_USERNAME = "campus_market"
$env:DB_PASSWORD = "填写你本机数据库账号的密码"
cd backend
mvn spring-boot:run
```

也可以使用本机 MySQL 管理工具执行 `database/migrations/` 中已确认的迁移脚本。首次开发前，先和组员确认当前数据库版本；不要重复执行已应用的迁移，也不要修改已共享的历史迁移文件。

## 迁移执行顺序（空库与存量环境）

正式目录当前的有效编号（2026-12-24 团队确认；V015/V016 由 C、D 的 M09 迁移占用，B 顺延到 V017～V019）：

| 顺序 | 脚本 | 内容 | 归属 |
|---|---|---|---|
| 1 | `V001__create_category_and_audit_log.sql` | `category`、`audit_log` | E · M08 |
| 2 | `V010__m08_audit_log_detail.sql` | `audit_log_detail`（唯一外键指向 `audit_log`） | E · M08 |
| 3 | `V011__m10_ai_audit_record.sql` | `ai_audit_record` | E · M10 |
| 4 | `V013__m10_conversation_risk_delivery.sql` | 会话风险投递 | A/E |
| 5 | `V014__m11_wanted_post.sql` | `wanted_post`（已执行，不得改写） | B · M11 |
| 6 | `V015__m09_credit_rules_v27.sql` | 信誉原因码 CHECK 迁移（来自 C 的分支） | C · M09 |
| 7 | `V016__m09_credit_maintenance.sql` | 信誉回填维护（来自 D 的分支） | D · M09 |
| 8 | `V017__m02_m03_item.sql` | `item`、`item_image`、`favorite` | B · M02/M03 |
| 9 | `V018__m03_keyword_subscription.sql` | `keyword_subscription`（应在 V017 之后执行） | B · M03 |
| 10 | `V019__m11_wanted_condition_expectation.sql` | `wanted_post.condition_expectation` 补列 | B · M11 |

- 空库按上表 1→10 顺序执行；`V010`～`V014` 内没有任何指向 `item`/`favorite` 的外键，B 的表可以延后建。
- **注意**：`V015`／`V016` 都作用在 `credit_score_log` 上，而该表目前只存在于 `drafts/V010__m09_credit.sql`，尚无正式建表迁移。空库必须先有 `credit_score_log` 才能应用这两条，否则会在 `ALTER TABLE` 处失败——这条待 C/D 补正式建表迁移。
- 存量环境（此前手动跑过 `drafts/` 脚本的库）以**空库重建**为准：`V017`、`V018` 用 `IF NOT EXISTS`，`V019` 用 `information_schema` 判断后再 `ALTER`，重复执行不会报错，但不会帮你清理旧结构与历史数据。
- `database/migrations/drafts/` 只放尚未拿到正式编号的草案。B 的 `V006__m02_m03_item.sql`、`V012__m03_keyword_subscription.sql`、`M11__wanted_condition_expectation_pending.sql` 已迁入 V017～V019 并从 `drafts/` 删除；其余草案仍待各自负责人领号（A 的 `drafts/V001__m01_auth.sql` 需改为 `V002`，其余从 `V020` 起顺延）。
- 迁移编号属工程约定，不因此升 SRS 版本；本表随每次新增迁移同步更新。

## 安全与配置

- `application.yml` 只提供本机连接默认值和环境变量入口，不保存真实密码。
- 不提交数据库口令、云数据库地址、个人数据或真实用户信息。
- `.env`、`.env.*.local` 和本机配置文件保持在忽略规则中。
- 新增迁移时说明所属模块、字段用途、索引/约束和回滚方式，并与相关模块负责人评审。
