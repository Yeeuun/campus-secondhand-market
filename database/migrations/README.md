# database/migrations

**Sprint2 之前的所有迁移脚本已归档到 `database/archive/pre-sprint2/`，不再执行。**

原因是那批脚本处于“碎片状态”，无法作为建库依据：

- 编号撞车：`V001` 有两个不同文件（`create_category_and_audit_log` 与 `drafts/m01_auth`），`V010` 也有两个；
- 编号断档：根目录只有 `V001/V010/V011/V013/V014/V015`，`V002–V009`、`V012` 留在 `drafts/` 未提升；
- 编号未定稿：4 个文件名为 `*_number_pending.sql`；
- 顺序依赖断裂：`V015` 要 `ALTER credit_score_log`，而该表只由 `drafts/V010` 创建，按文件名排序执行必然失败；
- 无执行记录：没有 `schema_version` 表，无法判断哪些跑过。

现在的结构真相源是 **`deploy/docker/initdb/01_schema.sql`**（Sprint2 冻结基线，22 张表）。

---

## 以后要改表结构，按这个流程

### 1. 新建一个变更文件

命名格式：`V<yyyyMMdd>_<两位序号>__简短描述.sql`

```
V20261224_01__m11_wanted_condition_expectation.sql
V20261228_01__m09_credit_rule_v28.sql
```

- 用**日期**而不是递增序号，五个人并行开发不会撞号；
- 一个文件只做一件事（加一张表、加一列、加一个索引）；
- **禁止** `_pending`、禁止无编号文件名。

### 2. 文件内容规则

| 允许 | 禁止 |
|---|---|
| `CREATE TABLE IF NOT EXISTS` | `DROP TABLE` |
| `ALTER TABLE ... ADD COLUMN` | 修改列类型（除非另附数据迁移脚本并已备份） |
| `ADD INDEX` / `ADD CONSTRAINT` | 删除列 / 删除数据 |
| 幂等 `INSERT ... ON DUPLICATE KEY UPDATE`（配置数据） | 大段业务数据 `INSERT`（有状态机的表手工插会产生不一致状态） |

### 3. 应用变更

```powershell
# 本地 MySQL
pwsh -File deploy\db-apply.ps1 -DbName campus_market_sprint2

# 数据库在 docker 里
pwsh -File deploy\db-apply.ps1 -Container campusmarket-db-1
```

脚本会读 `schema_version`，只执行没应用过的文件，成功后登记版本，所以重复运行是安全的。

### 4. 已有数据的线上库，改表前必须

1. `mysqldump` 备份（有数据后每次改表前都做）；
2. 云控制台打磁盘快照；
3. 先在本地/临时库上跑一遍新脚本；
4. 再对线上 `db-apply`；
5. `docker compose restart backend`。

### 5. PR 里必须写清

影响哪张表、是否需要回填数据、失败怎么回滚。
