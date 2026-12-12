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

## 安全与配置

- `application.yml` 只提供本机连接默认值和环境变量入口，不保存真实密码。
- 不提交数据库口令、云数据库地址、个人数据或真实用户信息。
- `.env`、`.env.*.local` 和本机配置文件保持在忽略规则中。
- 新增迁移时说明所属模块、字段用途、索引/约束和回滚方式，并与相关模块负责人评审。
